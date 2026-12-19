package com.dubtonic.app.data.playlist

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Copies a user-picked album cover into app-private storage so the playlist keeps working
 * after the photo picker's temporary grant expires. Images are downsampled to at most
 * [MAX_EDGE] pixels before being written as JPEG.
 */
@Singleton
class PlaylistCoverStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val directory: File
        get() = File(context.filesDir, DIRECTORY).apply { mkdirs() }

    fun fileFor(playlistId: String): File = File(directory, "$playlistId.jpg")

    suspend fun import(uri: Uri, playlistId: String): String? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while (
                bounds.outWidth / sample > MAX_EDGE ||
                bounds.outHeight / sample > MAX_EDGE
            ) {
                sample *= 2
            }

            val options = BitmapFactory.Options().apply { inSampleSize = sample }
            val bitmap = context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, options)
            } ?: return@runCatching null

            val target = File(directory, "$playlistId-${System.currentTimeMillis()}.jpg")
            FileOutputStream(target).use { output ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, 92, output)
            }
            bitmap.recycle()
            target.absolutePath
        }.getOrNull()
    }

    fun delete(path: String?) {
        if (path.isNullOrBlank()) return
        val candidate = runCatching { File(path).canonicalFile }.getOrNull() ?: return
        val root = runCatching { directory.canonicalFile }.getOrNull() ?: return
        if (!candidate.path.startsWith(root.path + File.separator)) return
        candidate.delete()
    }

    private companion object {
        const val DIRECTORY = "playlist_covers"
        const val MAX_EDGE = 1600
    }
}
