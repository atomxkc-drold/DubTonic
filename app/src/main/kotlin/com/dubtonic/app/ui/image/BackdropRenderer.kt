package com.dubtonic.app.ui.image

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The Now Playing backdrop, described once so the screen and the saved image cannot drift.
 *
 * The artwork is cropped to fill, mirrored, widened slightly and dimmed behind a bottom-heavy
 * scrim. [ArtworkBackdrop] draws exactly these values with Compose; [renderBackdrop] bakes them
 * into a bitmap at the screen's own resolution.
 */
object BackdropLook {
    /** The art sits slightly translucent over black. */
    const val ART_ALPHA = 0.90f

    /** Widened around the centre, so the mirror never shows a hard side edge. */
    const val SCALE_X = 1.08f

    /** Extra top shade that keeps the floating back arrow readable. */
    const val TOP_SCRIM_FRACTION = 0.22f

    const val TOP_SCRIM_ALPHA = 0.55f

    /** Vertical black scrim over the art: position (0..1) to alpha. */
    val SCRIM_STOPS: List<Pair<Float, Float>> = listOf(
        0f to 0.10f,
        0.30f to 0.28f,
        0.52f to 0.62f,
        0.78f to 0.86f,
        1f to 0.96f,
    )

    /** Compressed scrim for a popup, where the whole height must stay readable. */
    val MENU_SCRIM_STOPS: List<Pair<Float, Float>> = listOf(
        0f to 0.66f,
        0.5f to 0.58f,
        1f to 0.72f,
    )

    /** Artwork is downscaled to this width before blurring, which is plenty for a backdrop. */
    const val BLUR_WORK_WIDTH = 420

    /** Box blur passes; three approximate the Gaussian the screen's RenderEffect draws. */
    const val BLUR_PASSES = 3
}

/**
 * The composite baked for "Save backdrop to gallery" while Large artwork is selected: the
 * same blurred backdrop as Small and Medium with the square cover pinned to the very top of
 * the screen and the backdrop's blur bleeding up over its bottom edge. The numbers are shared
 * by [renderWallpaperBackdrop] and the saved image it produces.
 */
object WallpaperLook {
    /** The backdrop starts bleeding over the cover at this share of its height. */
    const val ART_BLEED_START = 0.75f

    /** By the bottom of the square the cover is fully replaced by the backdrop. */
    const val ART_FADE_END = 1f
}

/** Source rectangle of [centerCropRect], in bitmap pixels. */
data class ArtCrop(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
}

/**
 * The sub-rectangle of a [sourceWidth] x [sourceHeight] image that [ContentScale.Crop] would
 * show in a [targetWidth] x [targetHeight] box: the source keeps its aspect ratio and the
 * overflowing axis is cropped from both ends.
 */
fun centerCropRect(
    sourceWidth: Int,
    sourceHeight: Int,
    targetWidth: Int,
    targetHeight: Int,
): ArtCrop {
    if (sourceWidth <= 0 || sourceHeight <= 0 || targetWidth <= 0 || targetHeight <= 0) {
        return ArtCrop(0f, 0f, 0f, 0f)
    }
    val sourceAspect = sourceWidth.toFloat() / sourceHeight
    val targetAspect = targetWidth.toFloat() / targetHeight
    return if (sourceAspect > targetAspect) {
        // Source is wider: crop the sides.
        val width = sourceHeight * targetAspect
        val left = (sourceWidth - width) / 2f
        ArtCrop(left, 0f, left + width, sourceHeight.toFloat())
    } else {
        // Source is taller: crop the top and bottom.
        val height = sourceWidth / targetAspect
        val top = (sourceHeight - height) / 2f
        ArtCrop(0f, top, sourceWidth.toFloat(), top + height)
    }
}

/**
 * Blur radius to use on the downscaled working bitmap so that, once it is stretched back to
 * [outputWidth], a three-pass box blur covers roughly the same distance as the screen's blur.
 */
fun blurRadiusForWorkWidth(blurRadiusPx: Float, workWidth: Int, outputWidth: Int): Int {
    if (blurRadiusPx <= 0f || workWidth <= 0 || outputWidth <= 0) return 0
    return (blurRadiusPx * workWidth / outputWidth).roundToInt().coerceIn(0, workWidth)
}

/**
 * Separable box blur over packed ARGB pixels, repeated [passes] times. Edges are extended
 * rather than faded, so a cover never produces a dark rim. The artwork is opaque, so the
 * alpha channel is pinned to 255.
 */
fun blurPixels(
    pixels: IntArray,
    width: Int,
    height: Int,
    radius: Int,
    passes: Int,
): IntArray {
    if (radius <= 0 || passes <= 0 || width <= 0 || height <= 0) return pixels
    var current = pixels
    repeat(passes) {
        val horizontal = IntArray(current.size)
        val vertical = IntArray(current.size)
        boxBlurRows(current, horizontal, width, height, radius)
        boxBlurColumns(horizontal, vertical, width, height, radius)
        current = vertical
    }
    return current
}

private fun boxBlurRows(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int) {
    val diameter = radius * 2 + 1
    for (y in 0 until height) {
        val row = y * width
        var red = 0
        var green = 0
        var blue = 0
        for (offset in -radius..radius) {
            val pixel = source[row + offset.coerceIn(0, width - 1)]
            red += (pixel shr 16) and 0xFF
            green += (pixel shr 8) and 0xFF
            blue += pixel and 0xFF
        }
        for (x in 0 until width) {
            target[row + x] = pack(red / diameter, green / diameter, blue / diameter)
            val leaving = source[row + (x - radius).coerceIn(0, width - 1)]
            val entering = source[row + (x + radius + 1).coerceIn(0, width - 1)]
            red += ((entering shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
            green += ((entering shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
            blue += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}

private fun boxBlurColumns(source: IntArray, target: IntArray, width: Int, height: Int, radius: Int) {
    val diameter = radius * 2 + 1
    for (x in 0 until width) {
        var red = 0
        var green = 0
        var blue = 0
        for (offset in -radius..radius) {
            val pixel = source[offset.coerceIn(0, height - 1) * width + x]
            red += (pixel shr 16) and 0xFF
            green += (pixel shr 8) and 0xFF
            blue += pixel and 0xFF
        }
        for (y in 0 until height) {
            target[y * width + x] = pack(red / diameter, green / diameter, blue / diameter)
            val leaving = source[(y - radius).coerceIn(0, height - 1) * width + x]
            val entering = source[(y + radius + 1).coerceIn(0, height - 1) * width + x]
            red += ((entering shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
            green += ((entering shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
            blue += (entering and 0xFF) - (leaving and 0xFF)
        }
    }
}

private fun pack(red: Int, green: Int, blue: Int): Int =
    (0xFF shl 24) or ((red and 0xFF) shl 16) or ((green and 0xFF) shl 8) or (blue and 0xFF)

/** ARGB black with [alpha] in 0..1. */
internal fun blackWithAlpha(alpha: Float): Int =
    (alpha.coerceIn(0f, 1f) * 255f).roundToInt().let { (it and 0xFF) shl 24 }

/**
 * Bakes the wallpaper for Settings → Album Backdrops: the cover cropped to fill the screen
 * and blurred, with no mirrored flip and no dark gradient. Screens lay their own tint scrim
 * over it, so one saved file reads well in both the dark and light themes.
 */
fun renderAppBackdrop(
    source: Bitmap,
    width: Int,
    height: Int,
    blurRadiusPx: Float,
): Bitmap {
    require(width > 0 && height > 0) { "Backdrop size must be positive" }
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(Color.BLACK)

    val blurred = blurRadiusPx > 0.5f
    val workWidth = if (blurred) min(width, BackdropLook.BLUR_WORK_WIDTH) else width
    val workHeight = max(1, (height.toFloat() * workWidth / width).roundToInt())
    val work = Bitmap.createBitmap(workWidth, workHeight, Bitmap.Config.ARGB_8888)
    drawCoverArtwork(Canvas(work), source, workWidth, workHeight)

    val radius = if (blurred) {
        blurRadiusForWorkWidth(blurRadiusPx, workWidth, width)
    } else {
        0
    }
    val ready = if (radius > 0) blurredCopy(work, radius) else work
    canvas.drawBitmap(
        ready,
        null,
        Rect(0, 0, width, height),
        Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG),
    )

    if (ready !== work) ready.recycle()
    work.recycle()
    return output
}

/**
 * Bakes the Now Playing backdrop into a bitmap [width] x [height] with the artwork [source].
 *
 * Mirrored and widened like the live screen, blurred by [blurRadiusPx] (the dp setting times
 * the display density), then covered by the same scrims. With a zero radius the art stays sharp.
 */
fun renderBackdrop(
    source: Bitmap,
    width: Int,
    height: Int,
    blurRadiusPx: Float,
): Bitmap {
    require(width > 0 && height > 0) { "Wallpaper size must be positive" }
    val output = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(Color.BLACK)

    val blurred = blurRadiusPx > 0.5f
    val workWidth = if (blurred) min(width, BackdropLook.BLUR_WORK_WIDTH) else width
    val workHeight = max(1, (height.toFloat() * workWidth / width).roundToInt())
    val work = Bitmap.createBitmap(workWidth, workHeight, Bitmap.Config.ARGB_8888)
    drawMirroredArtwork(Canvas(work), source, workWidth, workHeight)

    val radius = if (blurred) {
        blurRadiusForWorkWidth(blurRadiusPx, workWidth, width)
    } else {
        0
    }
    val ready = if (radius > 0) blurredCopy(work, radius) else work

    val artPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG).apply {
        alpha = (BackdropLook.ART_ALPHA * 255f).roundToInt()
    }
    canvas.drawBitmap(ready, null, Rect(0, 0, width, height), artPaint)

    drawScrims(canvas, width, height)

    if (ready !== work) ready.recycle()
    work.recycle()
    return output
}

/**
 * Bakes the Large wallpaper into a bitmap [width] x [height]: the normal blurred backdrop with
 * the square cover on top, its lower edge cut away so the backdrop bleeds up into the art.
 */
fun renderWallpaperBackdrop(
    source: Bitmap,
    width: Int,
    height: Int,
    blurRadiusPx: Float,
): Bitmap {
    require(width > 0 && height > 0) { "Wallpaper size must be positive" }
    val output = renderBackdrop(source, width, height, blurRadiusPx)
    val canvas = Canvas(output)
    val side = min(width, height)

    val art = squareArt(source, side)
    maskSquare(
        art,
        positions = floatArrayOf(0f, WallpaperLook.ART_BLEED_START, WallpaperLook.ART_FADE_END),
        alphas = intArrayOf(255, 255, 0),
    )
    canvas.drawBitmap(art, 0f, 0f, Paint(Paint.FILTER_BITMAP_FLAG))
    art.recycle()

    return output
}

/** The cover centre-cropped into a [side] square. */
private fun squareArt(source: Bitmap, side: Int): Bitmap {
    val crop = centerCropRect(source.width, source.height, side, side)
    if (crop.width <= 0f || crop.height <= 0f) {
        return Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    }
    val square = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    Canvas(square).drawBitmap(
        source,
        Rect(
            crop.left.roundToInt(),
            crop.top.roundToInt(),
            crop.right.roundToInt(),
            crop.bottom.roundToInt(),
        ),
        RectF(0f, 0f, side.toFloat(), side.toFloat()),
        Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG),
    )
    return square
}

/** Cuts [bitmap]'s alpha with [alphas] at [positions] (0..1 across its height). */
private fun maskSquare(bitmap: Bitmap, positions: FloatArray, alphas: IntArray) {
    val mask = Paint().apply {
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        shader = LinearGradient(
            0f, 0f, 0f, bitmap.height.toFloat(),
            IntArray(alphas.size) { alphas[it] shl 24 },
            positions,
            Shader.TileMode.CLAMP,
        )
    }
    Canvas(bitmap).drawRect(
        0f,
        0f,
        bitmap.width.toFloat(),
        bitmap.height.toFloat(),
        mask,
    )
}

private fun drawMirroredArtwork(canvas: Canvas, source: Bitmap, width: Int, height: Int) {
    val crop = centerCropRect(source.width, source.height, width, height)
    if (crop.width <= 0f || crop.height <= 0f) return
    val src = Rect(
        crop.left.roundToInt(),
        crop.top.roundToInt(),
        crop.right.roundToInt(),
        crop.bottom.roundToInt(),
    )
    val dst = RectF(0f, 0f, width.toFloat(), height.toFloat())
    val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    canvas.save()
    canvas.scale(BackdropLook.SCALE_X, -1f, width / 2f, height / 2f)
    canvas.drawBitmap(source, src, dst, paint)
    canvas.restore()
}

private fun drawCoverArtwork(canvas: Canvas, source: Bitmap, width: Int, height: Int) {
    val crop = centerCropRect(source.width, source.height, width, height)
    if (crop.width <= 0f || crop.height <= 0f) return
    val src = Rect(
        crop.left.roundToInt(),
        crop.top.roundToInt(),
        crop.right.roundToInt(),
        crop.bottom.roundToInt(),
    )
    val dst = RectF(0f, 0f, width.toFloat(), height.toFloat())
    canvas.drawBitmap(source, src, dst, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
}

private fun blurredCopy(source: Bitmap, radius: Int): Bitmap {
    val width = source.width
    val height = source.height
    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)
    val blurred = blurPixels(pixels, width, height, radius, BackdropLook.BLUR_PASSES)
    return Bitmap.createBitmap(blurred, width, height, Bitmap.Config.ARGB_8888)
}

private fun drawScrims(canvas: Canvas, width: Int, height: Int) {
    val stops = BackdropLook.SCRIM_STOPS
    val colors = IntArray(stops.size) { blackWithAlpha(stops[it].second) }
    val positions = FloatArray(stops.size) { stops[it].first }
    val scrim = Paint().apply {
        shader = LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            colors, positions, Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), scrim)

    val topHeight = height * BackdropLook.TOP_SCRIM_FRACTION
    val top = Paint().apply {
        shader = LinearGradient(
            0f, 0f, 0f, topHeight,
            blackWithAlpha(BackdropLook.TOP_SCRIM_ALPHA), Color.TRANSPARENT,
            Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), topHeight, top)
}

/** File stem for a saved backdrop, e.g. `DubTonic_20261206-140311_Artist_Title`. */
fun backdropFileName(title: String, artist: String, timestampMillis: Long): String {
    val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(timestampMillis))
    val label = listOf(artist, title)
        .joinToString("_")
        .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
        .replace(Regex("_+"), "_")
        .replace(Regex("\\s+"), "_")
        .trim('_', ' ', '.')
        .take(60)
        .ifBlank { "DubTonic" }
    return "DubTonic_${stamp}_$label"
}
