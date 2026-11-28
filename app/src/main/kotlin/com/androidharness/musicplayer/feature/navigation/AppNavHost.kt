package com.androidharness.musicplayer.feature.navigation

import android.net.Uri
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.androidharness.musicplayer.feature.album.AlbumDetailScreen
import com.androidharness.musicplayer.feature.artist.ArtistDetailScreen
import com.androidharness.musicplayer.feature.home.HomeScreen
import com.androidharness.musicplayer.feature.library.LibraryScreen
import com.androidharness.musicplayer.feature.library.LibrarySection
import com.androidharness.musicplayer.feature.player.NowPlayingScreen
import com.androidharness.musicplayer.feature.player.PlayerViewModel
import com.androidharness.musicplayer.feature.settings.SettingsScreen
import com.androidharness.musicplayer.feature.song.SongDetailScreen
import com.androidharness.musicplayer.ui.theme.SpringSpecs

private const val HOME = "home"
private const val NOW_PLAYING = "now_playing"
private const val SETTINGS = "settings"

/** Library takes an optional section, so Home's Playlists pill can land on playlists. */
private const val LIBRARY = "library?section={section}"
private const val ARG_SECTION = "section"

/** Detail routes carry their id, so every cross-link is a real destination. */
private const val ARTIST_DETAIL = "artist/{artistId}"
private const val ALBUM_DETAIL = "album/{albumId}"
private const val SONG_DETAIL = "song/{trackId}"
private const val ARG_ARTIST_ID = "artistId"
private const val ARG_ALBUM_ID = "albumId"
private const val ARG_TRACK_ID = "trackId"

/** Subsonic ids can contain '/', '+', '?', so they are encoded into the path. */
internal fun artistRoute(artistId: String): String = "artist/${Uri.encode(artistId)}"

internal fun albumRoute(albumId: String): String = "album/${Uri.encode(albumId)}"

internal fun songRoute(trackId: String): String = "song/${Uri.encode(trackId)}"

internal fun libraryRoute(section: LibrarySection? = null): String =
    if (section == null) "library" else "library?section=${section.name}"

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun AppNavHost(playerViewModel: PlayerViewModel = hiltViewModel()) {
    val navController = rememberNavController()
    val ui by playerViewModel.uiSettings.collectAsStateWithLifecycle()
    val motion = remember(ui) { SpringSpecs(ui) }

    SharedTransitionLayout {
        NavHost(
            navController = navController,
            startDestination = HOME,
            enterTransition = {
                fadeIn(animationSpec = motion.gentle<Float>()) +
                    scaleIn(initialScale = 0.96f, animationSpec = motion.gentle<Float>())
            },
            exitTransition = {
                fadeOut(animationSpec = motion.gentle<Float>()) +
                    scaleOut(
                        targetScale = 1.03f,
                        animationSpec = motion.gentle<Float>(),
                    )
            },
            popEnterTransition = {
                fadeIn(animationSpec = motion.gentle<Float>()) +
                    scaleIn(
                        initialScale = 1.03f,
                        animationSpec = motion.gentle<Float>(),
                    )
            },
            popExitTransition = {
                fadeOut(animationSpec = motion.gentle<Float>()) +
                    scaleOut(
                        targetScale = 0.97f,
                        animationSpec = motion.gentle<Float>(),
                    )
            },
        ) {
            composable(HOME) {
                HomeScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onOpenLibrary = { navController.navigate(libraryRoute()) },
                    onOpenPlaylists = {
                        navController.navigate(libraryRoute(LibrarySection.PLAYLISTS))
                    },
                    onOpenPlayer = { navController.navigate(NOW_PLAYING) },
                    onOpenSettings = { navController.navigate(SETTINGS) },
                )
            }

            composable(
                route = LIBRARY,
                arguments = listOf(
                    navArgument(ARG_SECTION) {
                        type = NavType.StringType
                        defaultValue = LibrarySection.TRACKS.name
                        nullable = true
                    },
                ),
            ) { backStackEntry ->
                val requested = backStackEntry.arguments?.getString(ARG_SECTION)
                val section = LibrarySection.entries
                    .firstOrNull { it.name.equals(requested, ignoreCase = true) }
                    ?: LibrarySection.TRACKS
                LibraryScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onBack = { navController.popBackStack() },
                    onOpenPlayer = { navController.navigate(NOW_PLAYING) },
                    onOpenSettings = { navController.navigate(SETTINGS) },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                    initialSection = section,
                )
            }

            composable(NOW_PLAYING) {
                NowPlayingScreen(
                    sharedTransitionScope = this@SharedTransitionLayout,
                    animatedVisibilityScope = this@composable,
                    onBack = { navController.popBackStack() },
                    onOpenSettings = { navController.navigate(SETTINGS) },
                )
            }

            composable(SETTINGS) {
                SettingsScreen(onBack = { navController.popBackStack() })
            }

            composable(
                route = ARTIST_DETAIL,
                arguments = listOf(
                    navArgument(ARG_ARTIST_ID) { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val artistId = backStackEntry.arguments?.getString(ARG_ARTIST_ID).orEmpty()
                ArtistDetailScreen(
                    artistId = artistId,
                    onBack = { navController.popBackStack() },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                )
            }

            composable(
                route = ALBUM_DETAIL,
                arguments = listOf(
                    navArgument(ARG_ALBUM_ID) { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val albumId = backStackEntry.arguments?.getString(ARG_ALBUM_ID).orEmpty()
                AlbumDetailScreen(
                    albumId = albumId,
                    onBack = { navController.popBackStack() },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenSong = { id -> navController.navigate(songRoute(id)) },
                )
            }

            composable(
                route = SONG_DETAIL,
                arguments = listOf(
                    navArgument(ARG_TRACK_ID) { type = NavType.StringType },
                ),
            ) { backStackEntry ->
                val trackId = backStackEntry.arguments?.getString(ARG_TRACK_ID).orEmpty()
                SongDetailScreen(
                    trackId = trackId,
                    onBack = { navController.popBackStack() },
                    onOpenArtist = { id -> navController.navigate(artistRoute(id)) },
                    onOpenAlbum = { id -> navController.navigate(albumRoute(id)) },
                )
            }
        }
    }
}
