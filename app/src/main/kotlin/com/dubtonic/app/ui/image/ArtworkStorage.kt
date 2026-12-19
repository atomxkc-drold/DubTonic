package com.dubtonic.app.ui.image

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Bytes held by every image the app keeps on this phone: Coil's album/artist art cache,
 * embedded and folder covers copied out of local files, user-picked playlist covers and
 * saved album backdrops.
 *
 * Sizes are measured only when the storage card asks, and the whole scan stays on IO.
 */
@Singleton
class ArtworkStorage @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    fun bytes(): Long = imageDirectories().sumOf(::directoryBytes)

    private fun imageDirectories(): List<File> = listOf(
        // Coil's disk cache: album covers, artist portraits, YouTube thumbnails.
        File(context.cacheDir, "image_cache"),
        // Covers extracted from local files or borrowed from a folder image.
        File(context.filesDir, "local-artwork"),
        // Covers the user picked for a playlist.
        File(context.filesDir, "playlist_covers"),
        // Album backdrops and their small sharp cover badges.
        File(context.filesDir, BackdropStore.FOLDER),
    )

    private fun directoryBytes(directory: File): Long = runCatching {
        if (!directory.exists()) return@runCatching 0L
        directory.walkTopDown()
            .filter { it.isFile }
            .sumOf { it.length() }
    }.getOrDefault(0L)
}
