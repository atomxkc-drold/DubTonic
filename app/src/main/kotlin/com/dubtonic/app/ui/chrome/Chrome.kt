package com.dubtonic.app.ui.chrome

import com.dubtonic.app.feature.hints.hintAnchor
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextFieldColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.dubtonic.app.R
import com.dubtonic.app.ui.theme.FavoriteGold
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.theme.inkOn
import com.dubtonic.app.ui.icons.PlayerIcons
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Colour identity shared by Settings and Library so they sit with the home wall. */
data class ChromePalette(
    val ink: Color,
    val muted: Color,
    val base: Color,
    val accent: Color,
    val accentInk: Color,
    val dark: Boolean,
)

internal val DarkChrome = ChromePalette(
    ink = Color(0xFFF3F5E7),
    muted = Color(0xFFAEB6A4),
    base = Color(0xFF141519),
    accent = Color(0xFFC9E86B),
    accentInk = Color(0xFF10160A),
    dark = true,
)

internal val LightChrome = ChromePalette(
    ink = Color(0xFF000000),
    muted = Color(0xFF5F6368),
    base = Color(0xFFE4E5E8),
    accent = Color(0xFF2C39C8),
    accentInk = Color(0xFFF7F8F2),
    dark = false,
)

internal fun mattePalette(dark: Boolean): ChromePalette = if (dark) DarkChrome else LightChrome

val LocalChrome = staticCompositionLocalOf { DarkChrome }

/** Resolved built-in theme spec, or null when the original Matte Frost look is active. */
val LocalBuiltInTheme = staticCompositionLocalOf<BuiltInThemeSpec?> { null }

/** App theme preference: SYSTEM (automatic), LIGHT or DARK. */
val LocalThemeMode = staticCompositionLocalOf { "SYSTEM" }

/** Resolved dark state for the current theme mode, readable anywhere in the UI tree. */
val LocalDarkTheme = staticCompositionLocalOf { false }

/** How strongly extracted artwork colors tint glass surfaces. 0 is neutral charcoal. */
val LocalTintIntensity = staticCompositionLocalOf { 1f }

/** Fill transparency of the Home title pills, from the Pill transparency setting. */
val LocalPillTransparency = staticCompositionLocalOf { 0.35f }

/** When true, every screen paints the playing album art, blurred, behind its content. */
val LocalAlbumArtBackground = staticCompositionLocalOf { false }

/**
 * Absolute file path of a saved Album Backdrop the user pinned to the whole app. Takes
 * precedence over [LocalAlbumArtBackground]; null keeps the live art or the flat canvas.
 */
val LocalAppBackdrop = staticCompositionLocalOf<String?> { null }

/** User-picked custom background image; takes priority over album backdrops. */
val LocalCustomBackgroundPath = staticCompositionLocalOf<String?> { null }

/** Blur radius applied to the custom background image (Background blur setting). */
val LocalCustomBackgroundBlurDp = staticCompositionLocalOf { 40 }

/** Tint overlay strength over the custom background, from 0 (clear) to 0.85. */
val LocalCustomBackgroundTint = staticCompositionLocalOf { 0.22f }

/** True while a custom background image is active, so cards/pills stay translucent over it. */
val LocalCustomBackgroundActive = staticCompositionLocalOf { false }

/** Universal fade for heading text. */
val LocalTitleTransparency = staticCompositionLocalOf { 0f }

/** Universal fade for supporting text. */
val LocalSubtitleTransparency = staticCompositionLocalOf { 0f }

/** Universal fade for card and pill fills. */
val LocalBackgroundTransparency = staticCompositionLocalOf { 0f }

/**
 * Light theme only: how far the soft grey canvas is lifted toward paper white. Cards stay
 * white either way, so ink never has to change to remain readable.
 */
val LocalLightBackgroundWhite = staticCompositionLocalOf { 0f }

/**
 * The light-theme canvas. Dark mode keeps the flat black wall; light mode starts at
 * [AppWhite] and is lifted toward pure white by the Background white setting.
 */
@Composable
fun lightCanvas(): Color = lerp(
    AppWhite,
    Color.White,
    LocalLightBackgroundWhite.current.coerceIn(0f, 1f),
)

/** Global multiplier for elevation shadows. */
val LocalShadowScale = staticCompositionLocalOf { 1f }

/** User-picked or theme shadow tint; null keeps the neutral diffused black. */
val LocalShadowTint = staticCompositionLocalOf<Color?> { null }

/** Base alpha of the diffused shadow halo; built-in themes tune their own depth. */
val LocalShadowStrength = staticCompositionLocalOf { 0.20f }

/**
 * Shared elevation for every surface that floats over the ambient wash.
 *
 * The shadow is painted as a soft halo *outside* [shape] only. Android's native elevation
 * shadow also fills the area under the surface, so a frosted fill let it read through as a
 * dark rectangle — a big black square behind chips, cards and the mini player. The rings
 * below keep the lift and the user's Shadow amount / Shadow color settings without that
 * leak, and they transform with the surface when a parent rotates it in 3D.
 */
@Composable
fun Modifier.matteShadow(
    shape: Shape,
    elevation: Dp = 10.dp,
    color: Color? = null,
): Modifier {
    val scale = LocalShadowScale.current
    val radiusPx = with(LocalDensity.current) { elevation.toPx() } * scale
    if (radiusPx < 0.5f) return this
    val tint = color ?: LocalShadowTint.current ?: Color.Black
    if (tint.alpha <= 0.01f) return this
    // Source-coloured shadows (the action pills) carry their own alpha; the neutral and
    // user-picked tints use one shared, deliberately low strength.
    val strength = if (color != null) {
        (color.alpha * 0.55f).coerceIn(0.06f, 1f)
    } else {
        LocalShadowStrength.current
    }
    // Pulse: one shared beat value, read from the draw phase so a kick only redraws halos.
    val pulse = LocalPulseSignal.current
    return drawWithCache {
        val shapeOutline = shape.createOutline(size, layoutDirection, this)
        val rings = shadowRings(shapeOutline, size, radiusPx)
        val pivot = Offset(size.width / 2f, size.height / 2f)
        onDrawBehind {
            val beat = pulse?.value ?: 0f
            if (beat <= 0.002f) {
                rings.forEach { ring ->
                    drawPath(ring.path, tint.copy(alpha = strength * ring.weight))
                }
            } else {
                // The halo swells outward and brightens on the hit, then falls back with the
                // envelope. Scaling the cached rings keeps the beat path-allocation free.
                val swell = 1f + beat * 0.16f
                val lift = (strength * (1f + beat * 0.9f)).coerceIn(0f, 1f)
                scale(swell, swell, pivot) {
                    rings.forEach { ring ->
                        drawPath(ring.path, tint.copy(alpha = lift * ring.weight))
                    }
                }
            }
        }
    }
}

/** One feathered band of the halo, [weight] is its share of the shadow's alpha. */
private class ShadowRing(val path: Path, val weight: Float)

private fun shadowRings(outline: Outline, size: Size, radiusPx: Float): List<ShadowRing> {
    if (size.width <= 0f || size.height <= 0f) return emptyList()
    // Fine steps: wide bands showed as a hard-edged plate around pills, especially on dark
    // walls where a 0.07 alpha jump is several RGB levels.
    val steps = 12
    // Drop the halo a touch below the surface, so the top edge stays clean.
    val offsetY = radiusPx * 0.18f
    val surface = outline.toShadowPath()
    return (0 until steps).map { index ->
        val inner = radiusPx * index / steps
        val outer = radiusPx * (index + 1) / steps
        val band = Path().apply {
            op(
                outline.grownBy(outer, size, offsetY),
                outline.grownBy(inner, size, offsetY),
                PathOperation.Difference,
            )
        }
        // Path boolean ops keep the band outside the surface even with the drop offset,
        // without relying on a canvas ClipOp.Difference that some devices ignore.
        val outside = Path().apply {
            op(band, surface, PathOperation.Difference)
        }
        val falloff = 1f - index.toFloat() / steps
        ShadowRing(outside, falloff * falloff)
    }
}

/**
 * Grows the outline by [grow] px and drops it by [offsetY].
 *
 * Rounded surfaces grow their corner radius with the edge. Stretching the whole path instead
 * (the old scale-matrix route) grew a 44 dp pill's ends ~40% taller than its sides, which read
 * as a square plate behind every capsule. Only unknown [Outline.Generic] paths still stretch.
 */
private fun Outline.grownBy(grow: Float, size: Size, offsetY: Float): Path = when (this) {
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect.grownBy(grow, offsetY)) }
    is Outline.Rectangle -> Path().apply {
        addRect(rect.translate(0f, offsetY).inflate(grow))
    }
    is Outline.Generic -> path.grownByScale(grow, size, offsetY)
}

private fun RoundRect.grownBy(grow: Float, offsetY: Float): RoundRect {
    val left = left - grow
    val top = top - grow + offsetY
    val right = right + grow
    val bottom = bottom + grow + offsetY
    // A capsule is (w/2) rounded ends; growing the radius with the edge keeps it a capsule
    // instead of turning the ends into ellipses that bulge above and below the straight edge.
    val cap = minOf(right - left, bottom - top) / 2f
    fun CornerRadius.grown() = CornerRadius(
        x = (x + grow).coerceIn(0f, cap),
        y = (y + grow).coerceIn(0f, cap),
    )
    return RoundRect(
        left = left,
        top = top,
        right = right,
        bottom = bottom,
        topLeftCornerRadius = topLeftCornerRadius.grown(),
        topRightCornerRadius = topRightCornerRadius.grown(),
        bottomRightCornerRadius = bottomRightCornerRadius.grown(),
        bottomLeftCornerRadius = bottomLeftCornerRadius.grown(),
    )
}

/** The same outline, expanded by [grow] px on every side and shifted down by [offsetY]. */
private fun Path.grownByScale(grow: Float, size: Size, offsetY: Float): Path {
    val matrix = Matrix().apply {
        translate(size.width / 2f, size.height / 2f + offsetY)
        scale(
            1f + (2f * grow) / size.width,
            1f + (2f * grow) / size.height,
        )
        translate(-size.width / 2f, -size.height / 2f)
    }
    return Path().apply {
        addPath(this@grownByScale)
        transform(matrix)
    }
}

private fun Outline.toShadowPath(): Path = when (this) {
    is Outline.Rectangle -> Path().apply { addRect(rect) }
    is Outline.Rounded -> Path().apply { addRoundRect(roundRect) }
    is Outline.Generic -> path
}

/** Card/pill alpha after the Background transparency setting. */
@Composable
fun backgroundAlpha(alpha: Float): Float =
    alpha * (1f - LocalBackgroundTransparency.current.coerceIn(0f, 0.9f))

/** Retained for the Settings pill-blur control; pills now use matte translucent fills. */
val LocalPillBlur = staticCompositionLocalOf { 16 }

/** Artwork currently playing, so Home pills can wear the mini player's backdrop. */
val LocalPlayingArtwork = staticCompositionLocalOf<Uri?> { null }

/**
 * Matte pills draw a translucent tint over the canvas; they do not sample a live backdrop.
 *
 * Every pill on screen used to run its own Haze blur against the app-wide source layer.
 * During a scroll that meant re-blurring dozens of views each frame, stacked on top of the
 * scroll motion blur, which caused visible stutter. The design's own pill rule is a flat
 * translucent fill plus a soft shadow, so this is intentionally a no-op now.
 */
@Composable
fun Modifier.pillBlur(): Modifier = this

/**
 * Frosted label capsule: blurred backdrop, the tint as a slight shade of colour and one
 * light hairline edge. The caller clips to [shape]; this lays the glass over that clip.
 */
@Composable
fun Modifier.frostedPill(
    tint: Color,
    dark: Boolean,
    alpha: Float = 0.26f,
    shape: Shape = CircleShape,
    /** Only the pills inside the YOUR MUSIC card keep a hairline. */
    outline: Boolean = false,
): Modifier = this
    .pillBlur()
    .background(tint.copy(alpha = backgroundAlpha(alpha.coerceIn(0f, 1f))))
    .then(
        if (outline) {
            Modifier.border(
                width = 1.dp,
                color = if (dark) {
                    Color.White.copy(alpha = 0.16f)
                } else {
                    Color.Black.copy(alpha = 0.10f)
                },
                shape = shape,
            )
        } else {
            Modifier
        },
    )

/**
 * Frosted panel: the mini player's material for larger cards. A heavy haze blur under a
 * translucent tint and one light hairline, so the wallpaper reads through without gloss.
 */
@Composable
fun Modifier.frostedSurface(
    shape: Shape,
    tint: Color,
    dark: Boolean,
    @Suppress("UNUSED_PARAMETER") blurRadiusDp: Int = 24,
    borderAlpha: Float = if (dark) 0.16f else 0.30f,
): Modifier {
    // White cards on a light wall need a dark hairline; the white one only reads on dark.
    val edge = if (dark) {
        Color.White.copy(alpha = borderAlpha)
    } else {
        Color.Black.copy(alpha = (borderAlpha * 0.45f).coerceIn(0f, 0.14f))
    }
    // Static matte fill instead of per-frame Haze sampling: the backdrop behind cards is
    // already a flat or pre-blurred image, so a live blur added cost without visible gain.
    return this
        .background(tint.copy(alpha = backgroundAlpha(tint.alpha)))
        .border(1.dp, edge, shape)
}

/** Scales a fill's alpha by the pill transparency setting. Text and icons are never touched. */
fun Color.pillOpacity(transparency: Float): Color =
    copy(alpha = alpha * (1f - transparency).coerceIn(0.05f, 1f))

/** Charcoal the artwork tint fades toward when the intensity control is turned down. */
private val CharcoalBase = Color(0xFF14181A)

/** Pure black card/pill glass, matching the launcher icon's black field. */
val CharcoalGlass: Color = Color(0xFF1B1D23)

/** The deeper edge of a black card gradient. */
val CharcoalGlassDeep: Color = Color(0xFF111318)

/** Light-mode glass: the near-white Google Pixel surface. */
val PixelGlass: Color = Color(0xFFFFFFFF)

/** The flat light canvas behind every screen, matching Settings. */
val AppWhite: Color = Color(0xFFE4E5E8)

/** The flat black canvas the new UI draws cards on. */
val AppBlack: Color = Color(0xFF141519)

/**
 * Pulls an extracted artwork color toward neutral charcoal.
 * `intensity` 1 keeps the color as-is, 0 returns flat charcoal glass.
 */
fun blendToCharcoal(color: Color, intensity: Float): Color =
    lerp(CharcoalBase, color, intensity.coerceIn(0f, 1f))

/** Brand blue and lime, lifted from the launcher icon. */
val BrandBlue: Color = Color(0xFF1A22CC)
val BrandYellow: Color = Color(0xFFFFC21A)
/** Dark yellow/gold for the server source, readable with white in both themes. */
val BrandGold: Color = Color(0xFFC9E86B)
val PillInk: Color = Color(0xFF111111)

/**
 * Full-screen blurred album art with a tint scrim. Used when "Blurred album art
 * background" is on, on every screen that otherwise draws a flat canvas.
 */
@Composable
fun BlurredArtworkBackground(
    artwork: Uri?,
    tint: Color,
    blurRadiusDp: Int = 44,
    scrimAlpha: Float = 0.64f,
    modifier: Modifier = Modifier,
) {
    if (artwork == null) {
        Box(modifier.fillMaxSize().background(tint))
        return
    }
    val context = androidx.compose.ui.platform.LocalContext.current
    val request = remember(artwork) {
        coil3.request.ImageRequest.Builder(context)
            .data(artwork)
            .size(256)
            .build()
    }
    Box(modifier.fillMaxSize().background(tint)) {
        AsyncImage(
            model = request,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (blurRadiusDp > 0) {
                        Modifier.blur(blurRadiusDp.coerceIn(0, 100).dp)
                    } else {
                        Modifier
                    },
                ),
        )
        Box(Modifier.fillMaxSize().background(tint.copy(alpha = scrimAlpha)))
    }
}

/**
 * The backdrop the user saved under Settings → Album Backdrops, painted behind the whole
 * app. The image was already blurred when it was saved; this only crops it to the screen
 * and lays the screen's tint scrim over it so cards and text stay readable.
 */
@Composable
fun SavedBackdropBackground(
    path: String,
    tint: Color,
    scrimAlpha: Float,
    modifier: Modifier = Modifier,
    blurRadiusDp: Int = 0,
) {
    val blur = blurRadiusDp.coerceIn(0, 100)
    Box(modifier.fillMaxSize().background(tint)) {
        AsyncImage(
            model = File(path),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    if (blur > 0) {
                        scaleX = 1.10f
                        scaleY = 1.10f
                    }
                }
                .then(
                    if (blur > 0) Modifier.blur(blur.dp) else Modifier,
                ),
        )
        Box(Modifier.fillMaxSize().background(tint.copy(alpha = scrimAlpha)))
    }
}

@Composable
fun ChromeTheme(
    tintIntensity: Float = 1f,
    titleTransparency: Float = 0f,
    subtitleTransparency: Float = 0f,
    lightBackgroundWhite: Float = 0f,
    builtInTheme: com.dubtonic.app.domain.settings.BuiltInTheme =
        com.dubtonic.app.domain.settings.BuiltInTheme.MATTE_FROST,
    content: @Composable () -> Unit,
) {
    val dark = when (LocalThemeMode.current.uppercase()) {
        "LIGHT" -> false
        "DARK" -> true
        else -> isSystemInDarkTheme()
    }
    // Fixed-appearance built-in themes only apply on their own side of light/dark; if the
    // mode and theme ever disagree, the adaptive Matte Frost palette steps in.
    val spec = BuiltInThemes.fixed(builtInTheme)?.takeIf { it.dark == dark }
    val base = spec?.chrome ?: if (dark) DarkChrome else LightChrome
    val titleFade = 1f - titleTransparency.coerceIn(0f, 0.9f)
    val subtitleFade = 1f - subtitleTransparency.coerceIn(0f, 0.9f)
    val palette = base.copy(
        // Keep palette.base in step with the canvas every screen paints, so pills, sheets
        // and menu surfaces composite their contrast over the real background.
        base = when {
            spec != null -> base.base
            dark -> base.base
            else -> lerp(base.base, Color.White, lightBackgroundWhite.coerceIn(0f, 1f))
        },
        ink = base.ink.copy(alpha = base.ink.alpha * titleFade),
        muted = base.muted.copy(alpha = base.muted.alpha * subtitleFade),
    )
    CompositionLocalProvider(
        LocalChrome provides palette,
        LocalDarkTheme provides dark,
        LocalBuiltInTheme provides spec,
        LocalTintIntensity provides tintIntensity.coerceIn(0f, 1f),
        LocalShadowTint provides (spec?.shadowTint),
        LocalShadowStrength provides (spec?.shadowStrength ?: 0.20f),
        content = content,
    )
}

/**
 * Backdrop used behind every screen that is not the home hero.
 *
 * Pinned Album Backdrop wins, then the live blurred artwork (when enabled), otherwise the
 * flat canvas. The old palette-driven aurora path was disabled in favour of this calmer
 * flat wall; keeping it compiled but unreachable only added dead code and unused anims.
 * The legacy parameters remain so call sites do not need to churn.
 */
@Suppress("UNUSED_PARAMETER")
@Composable
fun ChromeBackdrop(
    modifier: Modifier = Modifier,
    artwork: Uri? = null,
    primary: Color? = null,
    secondary: Color? = null,
    parallaxPx: Float = 0f,
    blurRadiusDp: Int = 44,
    reducedMotion: Boolean = false,
) {
    val chrome = LocalChrome.current
    val customBackdrop = LocalCustomBackgroundPath.current
        ?.takeIf { path -> File(path).isFile }
    val pinnedBackdrop = LocalAppBackdrop.current
    val hasBackdrop = customBackdrop != null || pinnedBackdrop != null ||
        (LocalAlbumArtBackground.current && artwork != null)
    Box(modifier.fillMaxSize()) {
        if (!hasBackdrop) {
            // Default theme walls: polished gloss black in dark mode, gloss white in light.
            GlossBackground(dark = chrome.dark, modifier = Modifier.fillMaxSize())
            return@Box
        }
        if (customBackdrop != null) {
            // Keep the user's photo clearly visible: only a light scrim for card legibility,
            // with the Background blur setting applied live.
            SavedBackdropBackground(
                path = customBackdrop,
                tint = chrome.base,
                scrimAlpha = LocalCustomBackgroundTint.current.coerceIn(0f, 0.85f),
                modifier = Modifier.fillMaxSize(),
                blurRadiusDp = LocalCustomBackgroundBlurDp.current,
            )
        } else if (pinnedBackdrop != null) {
            SavedBackdropBackground(
                path = pinnedBackdrop,
                tint = chrome.base,
                scrimAlpha = if (chrome.dark) 0.44f else 0.58f,
                modifier = Modifier.fillMaxSize(),
            )
        } else if (LocalAlbumArtBackground.current && artwork != null) {
            BlurredArtworkBackground(
                artwork = artwork,
                tint = chrome.base,
                blurRadiusDp = blurRadiusDp,
                scrimAlpha = if (chrome.dark) 0.62f else 0.72f,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // The ambient glow belongs to artwork/custom backdrops; the default gloss walls use
        // their own subtle sheen instead of coloured clouds.
        AmbientTopWash(
            primary = primary,
            secondary = secondary,
            modifier = Modifier.fillMaxSize(),
            intensity = if (customBackdrop != null) 0.06f else if (pinnedBackdrop != null) 0.25f else 1f,
        )
    }
}

/**
 * Default theme background: glossy black for dark mode and glossy white for light mode.
 * Cached gradients only — a soft top highlight, subtle diagonal sheen and bottom shade.
 */
@Composable
fun GlossBackground(
    dark: Boolean,
    modifier: Modifier = Modifier,
) {
    // Built-in themes repaint the same gloss wall in their own canvas colour (warm paper,
    // warm ink, pure white) without changing the gradient structure.
    val canvas = LocalBuiltInTheme.current?.chrome?.base
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val base = when {
                    canvas != null -> Brush.verticalGradient(
                        colors = listOf(
                            lerp(canvas, Color.White, if (dark) 0.05f else 0.10f),
                            canvas,
                            lerp(canvas, Color.Black, if (dark) 0.20f else 0.06f),
                        ),
                        startY = 0f,
                        endY = h,
                    )
                    dark -> Brush.verticalGradient(
                        colors = listOf(Color(0xFF09090B), Color(0xFF000000), Color(0xFF07080A)),
                        startY = 0f,
                        endY = h,
                    )
                    else -> Brush.verticalGradient(
                        colors = listOf(Color.White, Color(0xFFFAFBFC), Color(0xFFF1F2F5)),
                        startY = 0f,
                        endY = h,
                    )
                }
                val topGlow = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(
                            alpha = when {
                                canvas != null -> if (dark) 0.05f else 0.28f
                                dark -> 0.10f
                                else -> 0.85f
                            },
                        ),
                        Color.Transparent,
                    ),
                    center = Offset(w * 0.26f, h * 0.02f),
                    radius = w * 0.95f,
                )
                val sheen = Brush.linearGradient(
                    colors = listOf(
                        Color.Transparent,
                        Color.White.copy(
                            alpha = when {
                                canvas != null -> if (dark) 0.03f else 0.20f
                                dark -> 0.055f
                                else -> 0.55f
                            },
                        ),
                        Color.Transparent,
                    ),
                    start = Offset(0f, h * 0.10f),
                    end = Offset(w, h * 0.62f),
                )
                val bottomColor = when {
                    canvas != null -> lerp(canvas, Color.Black, if (dark) 0.35f else 0.12f)
                    dark -> Color.Black
                    else -> Color(0xFFDDE0E6)
                }
                val bottom = Brush.verticalGradient(
                    colors = listOf(
                        Color.Transparent,
                        bottomColor.copy(
                            alpha = when {
                                canvas != null -> if (dark) 0.45f else 0.30f
                                dark -> 0.55f
                                else -> 0.45f
                            },
                        ),
                    ),
                    startY = h * 0.62f,
                    endY = h,
                )
                onDrawWithContent {
                    drawContent()
                    drawRect(base)
                    drawRect(topGlow)
                    drawRect(sheen)
                    drawRect(bottom)
                }
            },
    )
}

/**
 * The app's text input pill: one shape, one border, one focused state, in both themes.
 * Replaces the assorted OutlinedTextFields so typing surfaces never drift apart.
 */
@Composable
fun ChromeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    label: String? = null,
    password: Boolean = false,
    keyboardOptions: KeyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
    onImeAction: (() -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focusRequester = remember { FocusRequester() }
    val tapInteraction = remember { MutableInteractionSource() }
    // Keep a local buffer. Callers like Settings persist on every keystroke through
    // DataStore, and feeding the stored value straight back made fast typing stutter and
    // push the cursor to the end. Outside changes land only while the field is idle.
    var text by remember { mutableStateOf(value) }
    LaunchedEffect(value, focused) {
        if (!focused && text != value) text = value
    }
    Column(modifier) {
        if (label != null) {
            Text(
                text = label.uppercase(),
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier.padding(start = 16.dp, bottom = 4.dp),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clip(CircleShape)
                .pillBlur()
                .background(
                    chrome.ink.copy(alpha = backgroundAlpha(0.07f)),
                )
                .border(
                    width = 1.dp,
                    color = if (focused) {
                        chrome.accent.copy(alpha = 0.55f)
                    } else {
                        chrome.ink.copy(alpha = 0.16f)
                    },
                    shape = CircleShape,
                )
                // The text itself is only ~20dp tall; tapping anywhere on the 52dp pill
                // should still put the caret in it.
                .clickable(
                    interactionSource = tapInteraction,
                    indication = null,
                ) { focusRequester.requestFocus() }
                .padding(horizontal = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                if (text.isEmpty() && placeholder != null) {
                    Text(
                        text = placeholder,
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = text,
                    onValueChange = { updated ->
                        text = updated
                        onValueChange(updated)
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = chrome.ink),
                    cursorBrush = SolidColor(chrome.accent),
                    interactionSource = interaction,
                    visualTransformation = if (password) {
                        PasswordVisualTransformation()
                    } else {
                        VisualTransformation.None
                    },
                    keyboardOptions = keyboardOptions,
                    keyboardActions = KeyboardActions(
                        onDone = { onImeAction?.invoke() },
                        onGo = { onImeAction?.invoke() },
                        onSearch = { onImeAction?.invoke() },
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                )
            }
        }
    }
}

/** Mono section header with an index, matching the home shelves. */@Composable
fun SectionLabel(
    index: String? = null,
    title: String,
    hint: String? = null,
    accent: Color = LocalChrome.current.accent,
    muted: Color = LocalChrome.current.muted,
    /** Null keeps the label inert; a value makes the whole row a collapsible header. */
    expanded: Boolean? = null,
    onToggle: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onToggle != null) {
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onToggle)
                        .padding(vertical = 4.dp)
                } else {
                    Modifier
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (index != null) {
            Text(
                text = index,
                color = accent,
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = title,
            color = muted,
            style = MaterialTheme.typography.labelSmall,
            fontFamily = FontFamily.Monospace,
            letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
        )
        Spacer(Modifier.weight(1f))
        if (hint != null) {
            Text(
                text = hint,
                color = muted.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }
        if (expanded != null) {
            Text(
                text = if (expanded) "\u25B4" else "\u25BE",
                color = muted.copy(alpha = 0.75f),
                style = MaterialTheme.typography.labelSmall,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}

/** Glass card used for settings groups, server form and library rows. */
@Composable
fun ChromePanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    contentAlpha: Float = 0.08f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val chrome = LocalChrome.current
    val tint = LocalTintIntensity.current
    val pillTransparency = if (LocalCustomBackgroundActive.current) {
        LocalPillTransparency.current
    } else {
        0f
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .matteShadow(shape = shape, elevation = 12.dp)
            .clip(shape)
            .background(
                (if (chrome.dark) {
                    CharcoalGlass.copy(alpha = backgroundAlpha(0.86f))
                } else {
                    // Solid white card, mirroring the dark theme's near-solid black one.
                    PixelGlass.copy(
                        alpha = backgroundAlpha(
                            (0.94f + contentAlpha * 0.3f).coerceIn(0.94f, 0.98f),
                        ),
                    )
                }).pillOpacity(pillTransparency),
            )
            .then(
                // On the lifted light canvas a white card needs a dark hairline to read.
                if (chrome.dark) {
                    Modifier
                } else {
                    Modifier.border(1.dp, chrome.ink.copy(alpha = 0.07f), shape)
                },
            )
            .padding(16.dp),
        content = content,
    )
}

@Composable
fun ChromeTopBar(
    title: String,
    kicker: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    onSecret: (() -> String?)? = null,
    username: String? = null,
    action: (@Composable () -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(chrome.ink.copy(alpha = 0.08f))
                    
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = chrome.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = kicker.uppercase(),
                    color = chrome.muted,
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    letterSpacing = MaterialTheme.typography.labelSmall.letterSpacing,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (username != null) UsernamePill(username)
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    brush = Brush.linearGradient(
                        listOf(chrome.ink, lerp(chrome.ink, chrome.accent, 0.7f)),
                    ),
                ),
            )
        }
        if (onSettings != null) {
            SettingsGearButton(
                onClick = onSettings,
                onSecret = onSecret,
            )
        }
        action?.invoke()
    }
}

@Composable
fun chromeFieldColors(): TextFieldColors {
    val chrome = LocalChrome.current
    return OutlinedTextFieldDefaults.colors(
        focusedContainerColor = chrome.ink.copy(alpha = 0.07f),
        unfocusedContainerColor = chrome.ink.copy(alpha = 0.05f),
        focusedBorderColor = Color.Transparent,
        unfocusedBorderColor = Color.Transparent,
        focusedTextColor = chrome.ink,
        unfocusedTextColor = chrome.ink,
        cursorColor = chrome.accent,
        focusedLabelColor = chrome.accent,
        unfocusedLabelColor = chrome.muted,
        focusedPlaceholderColor = chrome.muted.copy(alpha = 0.7f),
        unfocusedPlaceholderColor = chrome.muted.copy(alpha = 0.7f),
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ChromeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    val shape = PillShape
    Box(
        modifier = modifier
            .height(44.dp)
            .clip(shape)
            .pillBlur()
            .background(
                (if (selected) {
                    chrome.accent
                } else if (chrome.dark) {
                    chrome.ink.copy(alpha = 0.07f)
                } else {
                    PixelGlass
                }).pillOpacity(LocalPillTransparency.current),
            )
            
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) chrome.accentInk else chrome.ink,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/**
 * Single-choice settings control. The closed state keeps the same frosted pill as
 * [ChromeChip] but shows the current choice and a chevron; tapping opens the matte popup
 * menu instead of wrapping a row of pills across the panel.
 */
@Composable
fun <T> ChromeDropdown(
    selected: T,
    options: List<Pair<T, String>>,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentDescription: String? = null,
) {
    val chrome = LocalChrome.current
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.first == selected }?.second
        ?: options.firstOrNull()?.second.orEmpty()
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
                .clip(PillShape)
                .pillBlur()
                .background(
                    (if (chrome.dark) {
                        chrome.ink.copy(alpha = 0.07f)
                    } else {
                        PixelGlass
                    }).pillOpacity(LocalPillTransparency.current),
                )
                .then(
                    if (contentDescription != null) {
                        Modifier.semantics { this.contentDescription = contentDescription }
                    } else {
                        Modifier
                    },
                )
                .clickable(enabled = enabled) { expanded = true }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = selectedLabel,
                color = if (enabled) chrome.ink else chrome.muted,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = if (enabled) chrome.ink.copy(alpha = 0.7f) else chrome.muted,
                modifier = Modifier.size(20.dp),
            )
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = chrome.ink
                .copy(alpha = if (chrome.dark) 0.16f else 0.10f)
                .compositeOver(chrome.base),
            shape = RoundedCornerShape(20.dp),
        ) {
            options.forEach { (value, label) ->
                val active = value == selected
                DropdownMenuItem(
                    text = {
                        Text(
                            text = label,
                            color = if (active) chrome.accent else chrome.ink,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                        )
                    },
                    trailingIcon = if (active) {
                        {
                            Icon(
                                imageVector = Icons.Filled.Check,
                                contentDescription = null,
                                tint = chrome.accent,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}

/** Launcher field colours: amber radial, matching ic_launcher_background. */
private val IconFieldLight = Color(0xFFFFD470)
private val IconFieldMid = Color(0xFFFBAF2B)
private val IconFieldDeep = Color(0xFFE88A00)

/**
 * Small brand tile: amber field, azure beamed note, ink waveform.
 * Layer for layer the same mark as the launcher icon, so the header and Settings
 * crest never drift from what sits on the home screen.
 */
@Composable
fun BrandMark(size: Dp = 44.dp, modifier: Modifier = Modifier) {
    // The launcher artwork itself, so the app header and the home-screen icon match.
    Image(
        painter = painterResource(R.drawable.ic_launcher_brand),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.26f)),
    )
}

/**
 * Neutral server mark in a soft bubble so it stays legible on artwork, on glass and on
 * the light theme. Pass a darker scrim when it sits on top of a cover.
 */
@Composable
fun ServerBadge(
    size: Dp = 34.dp,
    modifier: Modifier = Modifier,
    scrim: Color? = null,
    markScale: Float = 0.62f,
) {
    val chrome = LocalChrome.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(scrim ?: chrome.ink.copy(alpha = if (chrome.dark) 0.10f else 0.07f))
            ,
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = PlayerIcons.Server,
            contentDescription = "From the server",
            tint = if (scrim != null) Color.White else chrome.ink,
            modifier = Modifier.size(size * markScale),
        )
    }
}

/**
 * Pill used for the library / Subsonic name. It is brand yellow by default and takes
 * the custom library image's colour when one has been sampled for [LibraryIdentity].
 */
@Composable
fun UsernamePill(
    name: String,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 108.dp,
    large: Boolean = false,
    tint: Color? = null,
) {
    val sampled = tint ?: LocalLibraryIdentity.current.tint
    val background = sampled ?: BrandYellow
    val ink = if (sampled != null) inkOn(sampled) else PillInk
    Box(
        modifier = modifier
            .widthIn(max = maxWidth)
            .clip(PillShape)
            .background(background)
            .padding(
                horizontal = if (large) 12.dp else 8.dp,
                vertical = if (large) 6.dp else 3.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.uppercase(),
            color = ink,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = if (large) 13.sp else 11.sp,
            ),
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            letterSpacing = if (large) 0.3.sp else 0.5.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Full brand cluster: the DubTonic mark and wordmark, with the library's own image and
 * title in a yellow pill underneath. The app is source-agnostic, so no service label.
 */
/** Round search affordance for the brand header, matching the settings button. */
@Composable
fun HeaderSearchButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val chrome = LocalChrome.current
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(chrome.ink.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = "Search",
            tint = chrome.ink,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** Entry point to Smart Library: semantic search, moods and "more like this" on-device. */
@Composable
fun HeaderSmartButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val chrome = LocalChrome.current
    Box(
        modifier = modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(chrome.ink.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            com.dubtonic.app.ui.icons.PlayerIcons.Sparkle,
            contentDescription = "Smart library",
            tint = chrome.accent,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun Modifier.hintAnchorIf(id: String?): Modifier =
    if (id != null) this.hintAnchor(id) else this

@Composable
fun BrandHeader(
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
    onSecret: (() -> String?)? = null,
    settingsHintAnchor: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val chrome = LocalChrome.current
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BrandMark(size = 40.dp)
        Spacer(Modifier.width(10.dp))
        Text(
            text = "DubTonic",
            color = chrome.ink,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )
        if (trailing != null) {
            trailing.invoke()
            Spacer(Modifier.width(8.dp))
        }
        if (onSettings != null) {
            SettingsGearButton(
                onClick = onSettings,
                onSecret = onSecret,
                modifier = Modifier.hintAnchorIf(settingsHintAnchor),
            )
        }
    }
}

/**
 * Settings gear shared by the Home brand header and the inner-page top bars.
 *
 * It spins once on entry, twirls now and then while idle, and winds up while a finger
 * rests on it. Holding it for five seconds fires the secret "Lucky dip" — a fast
 * three-turn spin with a gold halo, a haptic kick and a shuffled set of liked songs.
 */
@Composable
private fun SettingsGearButton(
    onClick: () -> Unit,
    onSecret: (() -> String?)?,
    modifier: Modifier = Modifier,
) {
    val chrome = LocalChrome.current
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val currentOnClick by rememberUpdatedState(onClick)
    val currentOnSecret by rememberUpdatedState(onSecret)

    var pressing by remember { mutableStateOf(false) }
    val spin = remember { Animatable(0f) }
    val idle = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }

    // A twin twirl on entry, then the odd idle spin so the gear feels like it belongs here.
    LaunchedEffect(Unit) {
        delay(450)
        idle.animateTo(720f, tween(1300, easing = FastOutSlowInEasing))
        idle.snapTo(0f)
        while (true) {
            delay(14_000L + kotlin.random.Random.nextLong(0, 14_000))
            idle.animateTo(360f, tween(1100, easing = LinearEasing))
            idle.snapTo(0f)
        }
    }

    // While held, the gear winds up like a spring.
    LaunchedEffect(pressing) {
        if (pressing) {
            while (true) {
                spin.animateTo(spin.value + 360f, tween(900, easing = LinearEasing))
            }
        } else {
            spin.snapTo(0f)
        }
    }

    val pressScale by animateFloatAsState(
        targetValue = if (pressing) 0.92f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "settingsGearScale",
    )
    val pulse = when {
        burst.value <= 0f -> 0f
        burst.value < 0.25f -> burst.value / 0.25f
        else -> ((1f - burst.value) / 0.75f).coerceIn(0f, 1f)
    }
    val tint = lerp(chrome.ink, FavoriteGold, pulse * 0.95f)

    Box(modifier = modifier.size(44.dp), contentAlignment = Alignment.Center) {
        if (burst.value > 0f) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .graphicsLayer {
                        val s = 1f + burst.value * 0.85f
                        scaleX = s
                        scaleY = s
                        alpha = (1f - burst.value).coerceIn(0f, 1f)
                    }
                    .border(2.dp, FavoriteGold, CircleShape),
            )
        }
        Box(
            modifier = Modifier
                .size(44.dp)
                .graphicsLayer {
                    scaleX = pressScale * (1f + 0.08f * pulse)
                    scaleY = pressScale * (1f + 0.08f * pulse)
                }
                .clip(CircleShape)
                .background(chrome.ink.copy(alpha = if (pressing) 0.16f else 0.08f))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onPress = {
                            pressing = true
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            val released = withTimeoutOrNull(5000) { tryAwaitRelease() }
                            pressing = false
                            if (released == null) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val message = currentOnSecret?.invoke()
                                if (message != null) {
                                    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                                }
                                scope.launch {
                                    burst.snapTo(0f)
                                    burst.animateTo(1f, tween(950, easing = FastOutSlowInEasing))
                                    burst.snapTo(0f)
                                }
                            }
                        },
                        onTap = { currentOnClick() },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Default.Settings,
                contentDescription = "Settings",
                tint = tint,
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer {
                        rotationZ = spin.value + idle.value + burst.value * 1080f
                    },
            )
        }
    }
}
