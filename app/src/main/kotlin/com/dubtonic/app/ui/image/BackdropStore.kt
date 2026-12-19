package com.dubtonic.app.ui.image

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.dubtonic.app.domain.settings.SavedBackdrop
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * App-private storage for Settings → Album Backdrops. Each entry keeps two JPEGs: the
 * screen-sized blurred backdrop that paints the app, and a small copy of the sharp cover
 * used as the row's badge. Nothing here touches the phone's gallery or needs a permission.
 */
object BackdropStore {
    const val FOLDER = "backdrops"

    /** Longest side of the cover badge; 320 px stays sharp at the row's 24–34 dp size. */
    private const val ART_BADGE_PX = 320

    private const val BACKDROP_QUALITY = 86
    private const val BADGE_QUALITY = 88

    fun file(context: Context, name: String): File = File(folder(context), name)

    fun folder(context: Context): File = File(context.filesDir, FOLDER)

    /**
     * Writes the backdrop and its cover badge. Returns the stored file names, or null when
     * the encoder could not write. The caller owns [backdrop] and [art].
     */
    fun save(
        context: Context,
        id: String,
        backdrop: Bitmap,
        art: Bitmap?,
    ): Pair<String, String?>? = runCatching {
        val directory = folder(context).apply { mkdirs() }
        val backdropFile = File(directory, "$id.jpg")
        FileOutputStream(backdropFile).use { stream ->
            check(backdrop.compress(Bitmap.CompressFormat.JPEG, BACKDROP_QUALITY, stream)) {
                "Backdrop encode failed"
            }
        }

        val artFile = art?.let { cover ->
            val badge = scaledBadge(cover)
            val file = File(directory, "${id}_art.jpg")
            try {
                FileOutputStream(file).use { stream ->
                    check(badge.compress(Bitmap.CompressFormat.JPEG, BADGE_QUALITY, stream)) {
                        "Cover encode failed"
                    }
                }
            } finally {
                if (badge !== cover) badge.recycle()
            }
            file.name
        }

        backdropFile.name to artFile
    }.onFailure { error ->
        Log.e("DubTonic", "Album backdrop save failed", error)
    }.getOrNull()

    fun delete(context: Context, backdrop: SavedBackdrop) {
        file(context, backdrop.backdropFile).delete()
        backdrop.artFile?.let { file(context, it).delete() }
    }

    /**
     * Deletes any backdrop file the saved history no longer references, so lowering the
     * history cap or removing an entry never leaves orphaned megabytes behind.
     */
    fun prune(context: Context, saved: List<SavedBackdrop>) {
        val keep = saved
            .flatMap { listOfNotNull(it.backdropFile, it.artFile) }
            .toSet()
        folder(context).listFiles()?.forEach { file ->
            if (file.isFile && file.name !in keep) file.delete()
        }
    }

    private fun scaledBadge(source: Bitmap): Bitmap {
        val longest = max(source.width, source.height)
        if (longest <= ART_BADGE_PX) return source
        val scale = ART_BADGE_PX.toFloat() / longest
        return Bitmap.createScaledBitmap(
            source,
            (source.width * scale).roundToInt().coerceAtLeast(1),
            (source.height * scale).roundToInt().coerceAtLeast(1),
            true,
        )
    }
}
