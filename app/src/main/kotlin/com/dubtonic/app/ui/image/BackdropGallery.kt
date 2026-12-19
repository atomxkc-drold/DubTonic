package com.dubtonic.app.ui.image

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import java.io.File
import java.io.FileOutputStream

/**
 * Writes the rendered backdrop into the phone's gallery under Pictures/DubTonic.
 *
 * On Android 10+ this goes through MediaStore and needs no permission. On API 26-28 the same
 * folder is written directly, which needs WRITE_EXTERNAL_STORAGE.
 */
object BackdropGallery {
    const val FOLDER_NAME = "DubTonic"
    const val RELATIVE_FOLDER = "Pictures/$FOLDER_NAME"

    private const val MIME_TYPE = "image/png"

    /** Saves [bitmap] as PNG and returns the folder it landed in, or null on failure. */
    fun save(context: Context, bitmap: Bitmap, displayName: String): String? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveWithMediaStore(context, bitmap, displayName)
        } else {
            saveToPublicPictures(context, bitmap, displayName)
        }
    } catch (e: Exception) {
        Log.e("DubTonic", "Backdrop gallery save failed", e)
        null
    }

    private fun saveWithMediaStore(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
    ): String? {
        val resolver = context.contentResolver
        val collection = MediaStore.Images.Media.getContentUri(
            MediaStore.VOLUME_EXTERNAL_PRIMARY,
        )
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "$displayName.png")
            put(MediaStore.Images.Media.MIME_TYPE, MIME_TYPE)
            put(MediaStore.Images.Media.RELATIVE_PATH, RELATIVE_FOLDER)
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: return null
        try {
            resolver.openOutputStream(uri)?.use { stream ->
                if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IllegalStateException("PNG encode failed")
                }
            } ?: throw IllegalStateException("No output stream")
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return RELATIVE_FOLDER
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
    }

    @Suppress("DEPRECATION")
    private fun saveToPublicPictures(
        context: Context,
        bitmap: Bitmap,
        displayName: String,
    ): String? {
        val pictures = Environment.getExternalStoragePublicDirectory(
            Environment.DIRECTORY_PICTURES,
        )
        val folder = File(pictures, FOLDER_NAME)
        if (!folder.exists() && !folder.mkdirs()) return null
        val file = File(folder, "$displayName.png")
        FileOutputStream(file).use { stream ->
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                throw IllegalStateException("PNG encode failed")
            }
        }
        MediaScannerConnection.scanFile(
            context,
            arrayOf(file.absolutePath),
            arrayOf(MIME_TYPE),
            null,
        )
        return RELATIVE_FOLDER
    }
}
