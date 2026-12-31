package com.dubtonic.app.ui.image

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.core.graphics.drawable.toBitmap
import androidx.palette.graphics.Palette
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.dubtonic.app.domain.settings.AlbumColorMode
import com.dubtonic.app.ui.chrome.BuiltInThemes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class AlbumColors(
    val primary: Color = Color(0xFF00A98F),
    val secondary: Color = Color(0xFF5C6BFF),
    val background: Color = Color(0xFF070A09),
    val onPrimary: Color = Color(0xFF04100D),
    /** Distinct swatches from the artwork, for components that need several colours at once. */
    val accents: List<Color> = emptyList(),
)

/**
 * Extracts the colour identity of album art once and caches the result per
 * [AlbumColorMode], so switching the mode never re-decodes artwork for a mode
 * the session already visited.
 */
@Singleton
class AlbumPaletteRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val images: AppImageLoader,
    private val settings: com.dubtonic.app.domain.repository.SettingsRepository,
) {
    private val cache = LruCache<String, AlbumColors>(256)
    private val accentCache = LruCache<String, Int>(32)
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<AlbumColors>>()

    fun clearCache() {
        cache.evictAll()
        accentCache.evictAll()
    }

    /**
     * The characteristic colour of an image, ignoring theme presets and tint intensity.
     * Used by the library title pill so it matches the custom library picture rather than
     * borrowing the album palette or the brand yellow.
     */
    suspend fun accentColorFor(model: Any?): Color? = withContext(Dispatchers.Default) {
        if (model == null) return@withContext null
        val key = when (model) {
            is java.io.File -> "${model.absolutePath}|${model.lastModified()}|${model.length()}"
            else -> model.toString()
        }
        accentCache.get(key)?.let { return@withContext Color(it) }

        val result = runCatching {
            images.loader.execute(
                ImageRequest.Builder(context)
                    .data(model)
                    .size(64)
                    .allowHardware(false)
                    .build()
            )
        }.getOrNull()
        val bitmap = (result as? SuccessResult)
            ?.image
            ?.let { image -> runCatching { image.toBitmap(64, 64) }.getOrNull() }
            ?: return@withContext null
        val palette = runCatching {
            Palette.from(bitmap)
                .maximumColorCount(24)
                .clearFilters()
                .generate()
        }.getOrNull() ?: return@withContext null
        val swatch = palette.vibrantSwatch
            ?: palette.lightVibrantSwatch
            ?: palette.darkVibrantSwatch
            ?: palette.dominantSwatch
            ?: palette.mutedSwatch
            ?: return@withContext null
        val rgb = swatch.rgb
        accentCache.put(key, rgb)
        Color(rgb)
    }

    suspend fun colorsFor(
        uri: Uri?,
        mode: AlbumColorMode = AlbumColorMode.VIBRANT,
    ): AlbumColors = withContext(Dispatchers.Default) {
        val ui = settings.settings.value.ui
        // A saved theme preset can pin a palette; while one is applied every screen sees it,
        // instead of the current album's colours.
        ui.forcedPalette?.let { pinned ->
            return@withContext pinned.toAlbumColors()
        }
        // Built-in themes pin their own colour story so glass, pills and the aurora stay in
        // the theme's palette instead of following every album cover.
        BuiltInThemes.albumPalette(ui.builtInTheme)?.let { pinned ->
            return@withContext pinned.toAlbumColors()
        }
        val intensity = ui.tintIntensity.coerceIn(0f, 1f)
        if (uri == null) return@withContext defaultsFor(mode, intensity)

        // Quantised so dragging the tint slider cannot flood the 256-entry cache.
        val cacheKey = "${mode.name}|${(intensity * 20f).roundToInt()}|$uri"
        cache.get(cacheKey)?.let { return@withContext it }

        // Several screens ask for the current track's palette at the same moment. Let one
        // decode/extract run and share the result with the others instead of duplicating it.
        val waiter = inFlight[cacheKey]
        if (waiter != null) return@withContext waiter.await()
        val gate = CompletableDeferred<AlbumColors>()
        val existing = inFlight.putIfAbsent(cacheKey, gate)
        if (existing != null) return@withContext existing.await()

        try {
            val result = runCatching {
                images.loader.execute(
                    ImageRequest.Builder(context)
                        .data(uri)
                        .size(64)
                        .allowHardware(false)
                        .build()
                )
            }.getOrNull()

            val bitmap = (result as? SuccessResult)
                ?.image
                ?.let { image -> runCatching { image.toBitmap(64, 64) }.getOrNull() }
            val colors = if (bitmap == null) {
                defaultsFor(mode, intensity)
            } else {
                runCatching { fromBitmap(bitmap, mode, intensity) }
                    .getOrDefault(defaultsFor(mode, intensity))
            }
            cache.put(cacheKey, colors)
            gate.complete(colors)
            colors
        } catch (error: Throwable) {
            val fallback = defaultsFor(mode, intensity)
            gate.complete(fallback)
            throw error
        } finally {
            inFlight.remove(cacheKey, gate)
        }
    }

    private fun fromBitmap(bitmap: Bitmap, mode: AlbumColorMode, intensity: Float): AlbumColors {
        val palette = Palette.from(bitmap)
            .maximumColorCount(24)
            .clearFilters()
            .generate()

        val primarySwatch = primarySwatch(palette, mode)
        val primary = paint(primarySwatch?.rgb ?: DEFAULT_PRIMARY, mode, accent = true, intensity)
        val secondary = paint(
            secondarySwatch(palette, primarySwatch)?.rgb ?: DEFAULT_SECONDARY,
            mode,
            accent = true,
            intensity = intensity,
        )
        val background = paint(
            backgroundSwatch(palette, mode)?.rgb ?: DEFAULT_BACKGROUND,
            mode,
            accent = false,
            intensity = intensity,
        )

        val accents = listOfNotNull(
            palette.vibrantSwatch,
            palette.lightVibrantSwatch,
            palette.darkVibrantSwatch,
            palette.mutedSwatch,
            palette.lightMutedSwatch,
            palette.darkMutedSwatch,
        )
            .distinctBy { it.rgb }
            .map { paint(it.rgb, mode, accent = true, intensity) }

        return AlbumColors(
            primary = primary,
            secondary = secondary,
            background = background,
            onPrimary = if (primary.luminance() > 0.55f) Color(INK_DARK) else Color(INK_LIGHT),
            accents = accents,
        )
    }

    private fun primarySwatch(palette: Palette, mode: AlbumColorMode): Palette.Swatch? =
        when (mode) {
            AlbumColorMode.MUTED ->
                palette.mutedSwatch ?: palette.lightMutedSwatch ?: palette.darkMutedSwatch

            AlbumColorMode.VIBRANT ->
                palette.vibrantSwatch ?: palette.lightVibrantSwatch ?: palette.darkVibrantSwatch

            AlbumColorMode.MONOCHROME ->
                palette.dominantSwatch ?: palette.mutedSwatch ?: palette.vibrantSwatch
        } ?: palette.dominantSwatch ?: palette.vibrantSwatch ?: palette.mutedSwatch

    /**
     * Picks the most distinct second colour: a different hue beats a saturated
     * neighbour, and a populated swatch beats a one-pixel outlier.
     */
    private fun secondarySwatch(palette: Palette, primary: Palette.Swatch?): Palette.Swatch? {
        val primaryHue = primary?.hsl?.getOrNull(0) ?: -1f
        return palette.swatches
            .asSequence()
            .filter { it.population > 0 && it.rgb != primary?.rgb }
            .maxByOrNull { swatch ->
                val hue = swatch.hsl[0]
                val gap = if (primaryHue < 0f) {
                    0f
                } else {
                    val delta = abs(hue - primaryHue)
                    min(delta, 360f - delta) / 180f
                }
                gap * 1.6f + swatch.hsl[1] * 1.2f + swatch.population / 4096f * 0.15f
            }
    }

    private fun backgroundSwatch(palette: Palette, mode: AlbumColorMode): Palette.Swatch? =
        when (mode) {
            AlbumColorMode.VIBRANT ->
                palette.darkVibrantSwatch ?: palette.darkMutedSwatch

            AlbumColorMode.MUTED, AlbumColorMode.MONOCHROME ->
                palette.darkMutedSwatch ?: palette.darkVibrantSwatch
        }

    /**
     * Pushes one swatch colour through the selected mode. Accent colours get the
     * full treatment; backgrounds are always crushed toward black so the glass
     * never shows artwork detail.
     */
    private fun paint(rgb: Int, mode: AlbumColorMode, accent: Boolean, intensity: Float): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(rgb, hsv)
        when (mode) {
            AlbumColorMode.MUTED -> {
                hsv[1] = (hsv[1] * MUTED_SATURATION).coerceIn(0f, 1f)
            }

            AlbumColorMode.VIBRANT -> {
                // Only lift colours that already carry a hue; a grey cover must
                // stay grey instead of picking up an invented red cast.
                if (hsv[1] > 0.04f) {
                    hsv[1] = (hsv[1] * VIBRANT_SATURATION + 0.08f).coerceAtMost(1f)
                }
                if (accent) {
                    // A greyscale cover has no hue to amplify, so borrow the brand
                    // blue: the one mode that promises colour should never go flat.
                    if (hsv[1] < 0.06f) {
                        hsv[0] = BRAND_HUE
                        hsv[1] = 0.55f
                    }
                    hsv[2] = (hsv[2] * 1.08f + 0.04f).coerceIn(0.42f, 1f)
                }
            }

            AlbumColorMode.MONOCHROME -> {
                hsv[1] = 0f
                if (accent) hsv[2] = (hsv[2] * 0.9f + 0.08f).coerceIn(0.40f, 0.95f)
            }
        }
        // Tint intensity: 1 keeps the extracted colour, 0 drains it to neutral glass.
        if (accent) hsv[1] = (hsv[1] * intensity).coerceIn(0f, 1f)
        if (!accent) {
            hsv[2] = (hsv[2] * 0.55f).coerceIn(0.02f, 0.22f)
        }
        return Color(android.graphics.Color.HSVToColor(hsv))
    }

    private fun defaultsFor(mode: AlbumColorMode, intensity: Float): AlbumColors {
        val primary = paint(DEFAULT_PRIMARY, mode, accent = true, intensity = intensity)
        return AlbumColors(
            primary = primary,
            secondary = paint(DEFAULT_SECONDARY, mode, accent = true, intensity = intensity),
            background = paint(DEFAULT_BACKGROUND, mode, accent = false, intensity = intensity),
            onPrimary = if (primary.luminance() > 0.55f) Color(INK_DARK) else Color(INK_LIGHT),
        )
    }

    private fun Int.luminance(): Float {
        val r = android.graphics.Color.red(this) / 255f
        val g = android.graphics.Color.green(this) / 255f
        val b = android.graphics.Color.blue(this) / 255f
        return 0.2126f * r + 0.7152f * g + 0.0722f * b
    }

    private fun Color.luminance(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue

    private companion object {
        const val DEFAULT_PRIMARY = 0xFF2F6F63.toInt()
        const val DEFAULT_SECONDARY = 0xFF4A5A70.toInt()
        const val DEFAULT_BACKGROUND = 0xFF0B0F0E.toInt()

        const val MUTED_SATURATION = 0.65f
        const val VIBRANT_SATURATION = 1.9f

        /** HSV hue of the brand blue, used to revive greyscale covers. */
        const val BRAND_HUE = 232f

        const val INK_DARK = 0xFF0B0F0E.toInt()
        const val INK_LIGHT = 0xFFF4F7F5.toInt()
    }
}
