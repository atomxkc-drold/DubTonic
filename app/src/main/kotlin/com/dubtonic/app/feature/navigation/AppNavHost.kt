package com.dubtonic.app.feature.navigation

import androidx.compose.ui.platform.LocalContext
import com.dubtonic.app.ui.image.BackdropStore
import com.dubtonic.app.ui.chrome.LocalPillBlur
import com.dubtonic.app.ui.chrome.LocalPulseSignal
import com.dubtonic.app.ui.chrome.PulseDriver
import com.dubtonic.app.ui.chrome.PulseSignal
import com.dubtonic.app.ui.motion.LocalScrollActivity
import com.dubtonic.app.ui.motion.ScrollActivity
import androidx.compose.ui.Modifier
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import androidx.navigation.toRoute
import com.dubtonic.app.feature.album.AlbumDetailScreen
import com.dubtonic.app.feature.artist.ArtistDetailScreen
import com.dubtonic.app.feature.home.HomeScreen
import com.dubtonic.app.feature.library.LibraryScreen
import com.dubtonic.app.feature.library.LibrarySection
import com.dubtonic.app.feature.library.LocalListLayouts
import com.dubtonic.app.feature.mix.MixDetailScreen
import com.dubtonic.app.feature.player.NowPlayingScreen
import com.dubtonic.app.feature.player.PlayerViewModel
import com.dubtonic.app.feature.playlist.NewPlaylistScreen
import com.dubtonic.app.feature.playlist.PlaylistDetailScreen
import com.dubtonic.app.feature.playlistmaker.PlaylistMakerScreen
import com.dubtonic.app.feature.settings.SettingsScreen
import com.dubtonic.app.feature.song.SongDetailScreen
import com.dubtonic.app.feature.soundpulse.SoundPulseScreen
import com.dubtonic.app.feature.search.SearchScreen
import com.dubtonic.app.feature.smart.SmartScreen
import com.dubtonic.app.feature.youtube.YoutubeMusicScreen
import com.dubtonic.app.ui.chrome.LocalBuiltInTheme
import com.dubtonic.app.ui.chrome.LocalLibraryIdentity
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.LocalShadowStrength
import com.dubtonic.app.ui.chrome.LocalShadowTint
import com.dubtonic.app.ui.theme.SpringSpecs
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data object NowPlayingRoute

@Serializable
data object SettingsRoute

@Serializable
data object YoutubeRoute

@Serializable
data object PlaylistMakerRoute

@Serializable
data class LibraryRoute(val section: String? = null)

@Serializable
data class ArtistRoute(val artistId: String)

@Serializable
data class AlbumRoute(val albumId: String)

@Serializable
data class SongRoute(val trackId: String)

@Serializable
data class PlaylistRoute(val playlistId: String)

@Serializable
data class MixRoute(val mixId: String, val seed: Long, val index: Int)

@Serializable
data object NewPlaylistRoute

@Serializable
data object SoundPulseRoute

@Serializable
data object SearchRoute

@Serializable
data object SmartRoute

internal fun artistRoute(artistId: String) = ArtistRoute(artistId)

internal fun albumRoute(albumId: String) = AlbumRoute(albumId)

internal fun songRoute(trackId: String) = SongRoute(trackId)

internal fun playlistRoute(playlistId: String) = PlaylistRoute(playlistId)

internal fun mixRoute(mixId: String, seed: Long, index: Int) =
    MixRoute(mixId = mixId, seed = seed, index = index)

internal fun libraryRoute(section: LibrarySection? = null) =
    LibraryRoute(section = section?.name)

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavHost(
    playerViewModel: PlayerViewModel = hiltViewModel(),
    onNowPlayingChanged: (Boolean) -> Unit = {},
) {
    val navController = rememberNavController()
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val motion = remember(ui) { SpringSpecs(ui) }

    val identity by playerViewModel.libraryIdentity.collectAsStateWithLifecycle()
    val playingArtwork by remember(playerViewModel) {
        playerViewModel.playback
            .map { it.artworkUri }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = null)
    // Pulse: one beat value for every shadow on screen. The driver owns the beat maths; the
    // signal hands the draw phase a plain float.
    val pulse = remember { PulseSignal() }
    val scrollActivity = remember { ScrollActivity() }
    val playing by remember(playerViewModel) {
        playerViewModel.playback
            .map { it.isPlaying }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    PulseDriver(
        signal = pulse,
        levels = playerViewModel.levels,
        playing = playing,
        enabled = ui.pulseShadows && !ui.reducedMotion,
        strength = ui.pulseStrength,
    )
    // Absolute path of the Album Backdrop pinned to the whole app, resolved once per change.
    val context = LocalContext.current
    val customBackground = remember(ui.customBackgroundPath) {
        ui.customBackgroundPath?.let { path -> java.io.File(path) }?.takeIf { it.isFile }?.absolutePath
    }
    val appBackdrop = remember(ui.albumBackdrops, ui.appBackdropId, context) {
        ui.albumBackdrops
            .firstOrNull { it.id == ui.appBackdropId }
            ?.let { entry -> BackdropStore.file(context, entry.backdropFile) }
            ?.takeIf { it.isFile }
            ?.absolutePath
    }

    // Built-in themes supply their own shadow tint/depth; an explicit user shadow colour
    // still wins, while the Shadow amount slider keeps scaling the halo.
    val builtInSpec = LocalBuiltInTheme.current
    CompositionLocalProvider(
        LocalPillTransparency provides ui.pillTransparency,
        LocalListLayouts provides ui.listLayouts,
        com.dubtonic.app.ui.chrome.LocalAlbumArtBackground provides ui.albumArtBackground,
        com.dubtonic.app.ui.chrome.LocalAppBackdrop provides appBackdrop,
        com.dubtonic.app.ui.chrome.LocalCustomBackgroundPath provides customBackground,
        com.dubtonic.app.ui.chrome.LocalCustomBackgroundBlurDp provides ui.blurRadiusDp,
        com.dubtonic.app.ui.chrome.LocalCustomBackgroundTint provides ui.customBackgroundTint,
        com.dubtonic.app.ui.chrome.LocalCustomBackgroundActive provides (customBackground != null),
        com.dubtonic.app.ui.chrome.LocalBackgroundTransparency provides ui.backgroundTransparency,
        com.dubtonic.app.ui.chrome.LocalLightBackgroundWhite provides ui.lightBackgroundWhite,
        com.dubtonic.app.ui.chrome.LocalShadowScale provides ui.shadowScale,
        LocalShadowTint provides (ui.shadowTintArgb?.let {
            androidx.compose.ui.graphics.Color(it)
        } ?: builtInSpec?.shadowTint),
        LocalShadowStrength provides (builtInSpec?.shadowStrength ?: 0.20f),
        LocalPulseSignal provides pulse,
        LocalScrollActivity provides scrollActivity,
        LocalPillBlur provides ui.pillBlurDp,
        LocalLibraryIdentity provides identity,
        com.dubtonic.app.ui.chrome.LocalPlayingArtwork provides playingArtwork,
    ) {
    SharedTransitionLayout {
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            enterTransition = {
                fadeIn(animationSpec = motion.gentle<Float>()) +
                    scaleIn(initialScale = 0.96f, animationSpec = motion.gentle<Float>())
            },
            // Keep the screen underneath fully opaque while the next one enters. Fading it
            // out (or fading the previous one in during a pop) let the window show through
            // mid-transition, which is the black flash between screens.
            exitTransition = { ExitTransition.KeepUntilTransitionsFinished },
            // A pop reveals the destination instantly instead of fading it in over the
            // window: the outgoing screen above carries all the motion, so there is never a
            // frame where both screens are translucent.
            popEnterTransition = { EnterTransition.None },
            popExitTransition = {
                fadeOut(animationSpec = motion.gentle<Float>()) +
                    scaleOut(
                        targetScale = 0.94f,
                        animationSpec = motion.gentle<Float>(),
                    )
            },
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onOpenLibrary = { navController.navigate(libraryRoute()) },
                    onOpenLocalLibrary = {
                        navController.navigate(libraryRoute(LibrarySection.LOCAL))
                    },
                    onOpenYoutube = { navController.navigate(YoutubeRoute) },
                    onOpenSearch = { navController.navigate(SearchRoute) },
                    onOpenSmart = { navController.navigate(SmartRoute) },
                    onOpenPlaylists = {
                        navController.navigate(libraryRoute(LibrarySection.PLAYLISTS))
                    },
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                    onCreatePlaylist = { navController.navigate(NewPlaylistRoute) },
                    onOpenPlayer = { navController.navigate(NowPlayingRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenMix = { id, seed, index -> navController.navigate(mixRoute(id, seed, index)) },
                    onOpenSoundPulse = { navController.navigate(SoundPulseRoute) },
                    onOpenPlaylistMaker = { navController.navigate(PlaylistMakerRoute) },
                )
            }

            composable<LibraryRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<LibraryRoute>()
                val section = LibrarySection.entries
                    .firstOrNull { it.name.equals(route.section, ignoreCase = true) }
                    ?: LibrarySection.TRACKS
                LibraryScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(NowPlayingRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                    onCreatePlaylist = { navController.navigate(NewPlaylistRoute) },
                    initialSection = section,
                )
            }

            composable<NowPlayingRoute>(
                // The player rises from the mini player as a lifted card: a springy slide
                // plus a light scale, never a fade over black.
                enterTransition = {
                    slideInVertically(
                        initialOffsetY = { it },
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    ) + scaleIn(
                        initialScale = 0.96f,
                        animationSpec = spring(
                            dampingRatio = 0.88f,
                            stiffness = Spring.StiffnessMedium,
                        ),
                    )
                },
                exitTransition = { ExitTransition.KeepUntilTransitionsFinished },
                popEnterTransition = { EnterTransition.None },
                popExitTransition = {
                    fadeOut(animationSpec = tween(160)) +
                        scaleOut(targetScale = 0.97f, animationSpec = tween(160))
                },
            ) {
                androidx.compose.runtime.DisposableEffect(Unit) {
                    onNowPlayingChanged(true)
                    onDispose { onNowPlayingChanged(false) }
                }
                NowPlayingScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                )
            }

            composable<SettingsRoute> {
                SettingsScreen(
                    onBack = { navController.popBackStack() },
                    onOpenYoutube = { navController.navigate(YoutubeRoute) },
                )
            }

            composable<PlaylistMakerRoute> {
                PlaylistMakerScreen(
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(NowPlayingRoute) },
                )
            }

            composable<YoutubeRoute> {
                YoutubeMusicScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(NowPlayingRoute) },
                    onOpenSettings = { navController.navigate(SettingsRoute) },
                )
            }

            composable<SearchRoute> {
                SearchScreen(
                    onBack = { navController.popBackStack() },
                )
            }

            composable<SmartRoute> {
                SmartScreen(onBack = { navController.popBackStack() })
            }

            composable<ArtistRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<ArtistRoute>()
                ArtistDetailScreen(
                    artistId = route.artistId,
                    onBack = { navController.popBackStack() },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                )
            }

            composable<AlbumRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<AlbumRoute>()
                AlbumDetailScreen(
                    albumId = route.albumId,
                    onBack = { navController.popBackStack() },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                )
            }

            composable<SongRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<SongRoute>()
                SongDetailScreen(
                    trackId = route.trackId,
                    onBack = { navController.popBackStack() },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                )
            }

            composable<PlaylistRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<PlaylistRoute>()
                PlaylistDetailScreen(
                    playlistId = route.playlistId,
                    onBack = { navController.popBackStack() },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                    onOpenPlaylist = { id -> navController.navigate(playlistRoute(id)) },
                )
            }

            composable<MixRoute> { backStackEntry ->
                val route = backStackEntry.toRoute<MixRoute>()
                MixDetailScreen(
                    mixId = route.mixId,
                    seed = route.seed,
                    index = route.index,
                    onBack = { navController.popBackStack() },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                )
            }

            composable<SoundPulseRoute> {
                SoundPulseScreen(
                    onBack = { navController.popBackStack() },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                )
            }

            composable<NewPlaylistRoute> {
                NewPlaylistScreen(
                    onBack = { navController.popBackStack() },
                    onCreated = { id ->
                        navController.navigate(playlistRoute(id)) {
                            popUpTo<NewPlaylistRoute> { inclusive = true }
                        }
                    },
                )
            }
        }
    }
    }
}
