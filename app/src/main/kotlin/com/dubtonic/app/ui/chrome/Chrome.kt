package com.dubtonic.app.ui.chrome

import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import dev.chrisbanes.haze.HazeInput
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.blur.HazeBlurStyle
import dev.chrisbanes.haze.blur.hazeBlur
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
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.lerp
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
import com.dubtonic.app.R
import com.dubtonic.app.feature.home.HomeBackdrop
import com.dubtonic.app.feature.home.auroraFor
import com.dubtonic.app.feature.home.dayMood
import com.dubtonic.app.ui.theme.PillShape
import com.dubtonic.app.ui.icons.PlayerIcons
import java.io.File
import java.time.LocalTime

/** Colour identity shared by Settings and Library so they sit with the home wall. */
data class ChromePalette(
    val ink: Color,
    val muted: Color,
    val base: Color,
    val accent: Color,
    val accentInk: Color,
    val dark: Boolean,
)

private val DarkChrome = ChromePalette(
    ink = Color(0xFFF3F5E7),
    muted = Color(0xFFAEB6A4),
    base = Color(0xFF141519),
    accent = Color(0xFFC9E86B),
    accentInk = Color(0xFF10160A),
    dark = true,
)

private val LightChrome = ChromePalette(
    ink = Color(0xFF000000),
    muted = Color(0xFF5F6368),
    base = Color(0xFFE4E5E8),
    accent = Color(0xFF2C39C8),
    accentInk = Color(0xFFF7F8F2),
    dark = false,
)

val LocalChrome = staticCompositionLocalOf { DarkChrome }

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

/** User-picked shadow tint; null keeps the neutral diffused black. */
val LocalShadowTint = staticCompositionLocalOf<Color?> { null }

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
        0.20f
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

/** Backdrop blur radius for pills, in dp. */
val LocalPillBlur = staticCompositionLocalOf { 16 }

/** The screen-wide source that pills blur. Null outside the app root. */
val LocalHazeState = staticCompositionLocalOf<HazeState?> { null }

/** Artwork currently playing, so Home pills can wear the mini player's backdrop. */
val LocalPlayingArtwork = staticCompositionLocalOf<Uri?> { null }

/** Blurs whatever is behind the pill. Apply after clip, before the fill. */
@Composable
fun Modifier.pillBlur(): Modifier {
    val state = LocalHazeState.current ?: return this
    val radius = LocalPillBlur.current
    if (radius <= 0) return this
    return this.hazeBlur(
        input = HazeInput.Sources(state),
        style = HazeBlurStyle { blurRadius(radius.dp) },
    )
}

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
    blurRadiusDp: Int = 24,
    borderAlpha: Float = if (dark) 0.16f else 0.30f,
): Modifier {
    val state = LocalHazeState.current
    val glass = if (state != null && blurRadiusDp > 0) {
        hazeBlur(
            input = HazeInput.Sources(state),
            style = HazeBlurStyle { blurRadius(blurRadiusDp.dp) },
        )
    } else {
        this
    }
    // White cards on a light wall need a dark hairline; the white one only reads on dark.
    val edge = if (dark) {
        Color.White.copy(alpha = borderAlpha)
    } else {
        Color.Black.copy(alpha = (borderAlpha * 0.45f).coerceIn(0f, 0.14f))
    }
    return glass
        .background(tint.copy(alpha = backgroundAlpha(tint.alpha)))
        .border(1.dp, edge, shape)
}

/** Scales a fill's alpha by the pill transparency setting. Text and icons are never touched. */
fun Color.pillOpacity(transparency: Float): Color =
    copy(alpha = alpha * (1f - transparency).coerceIn(0.05f, 1f))

/** Charcoal the artwork tint fades toward when the intensity control is turned down. */
private val CharcoalBase = Color(0xFF14181A)

/** Pure black card/pill glass, matching the launcher icon's black field. */
val CharcoalGlass: Color = Color(0xFF000000)

/** The deeper edge of a black card gradient. */
val CharcoalGlassDeep: Color = Color(0xFF000000)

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
) {
    Box(modifier.fillMaxSize().background(tint)) {
        AsyncImage(
            model = File(path),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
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
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val base = if (dark) DarkChrome else LightChrome
    val titleFade = 1f - titleTransparency.coerceIn(0f, 0.9f)
    val subtitleFade = 1f - subtitleTransparency.coerceIn(0f, 0.9f)
    val palette = base.copy(
        // Keep palette.base in step with the canvas every screen paints, so pills, sheets
        // and menu surfaces composite their contrast over the real background.
        base = if (dark) {
            base.base
        } else {
            lerp(base.base, Color.White, lightBackgroundWhite.coerceIn(0f, 1f))
        },
        ink = base.ink.copy(alpha = base.ink.alpha * titleFade),
        muted = base.muted.copy(alpha = base.muted.alpha * subtitleFade),
    )
    CompositionLocalProvider(
        LocalChrome provides palette,
        LocalTintIntensity provides tintIntensity.coerceIn(0f, 1f),
        content = content,
    )
}

/** Aurora wall used behind every screen that is not the home hero. */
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
    val pinnedBackdrop = LocalAppBackdrop.current
    if (pinnedBackdrop != null) {
        SavedBackdropBackground(
            path = pinnedBackdrop,
            tint = chrome.base,
            scrimAlpha = if (chrome.dark) 0.56f else 0.70f,
            modifier = modifier,
        )
        return
    }
    if (LocalAlbumArtBackground.current && artwork != null) {
        BlurredArtworkBackground(
            artwork = artwork,
            tint = chrome.base,
            blurRadiusDp = blurRadiusDp,
            scrimAlpha = if (chrome.dark) 0.62f else 0.72f,
            modifier = modifier,
        )
        return
    }
    if (chrome.dark) {
        // Flat canvas, a touch lighter than pure black so cards and pills read as layers.
        Box(modifier.fillMaxSize().background(AppBlack))
        return
    }
    // Light mode mirrors it: a soft canvas under solid white cards. The Background white
    // setting lifts the canvas toward paper white without touching the cards' ink.
    Box(modifier.fillMaxSize().background(lightCanvas()))
    return
    val tint = LocalTintIntensity.current
    val mood = remember { dayMood(LocalTime.now().hour) }
    val primarySeed = primary ?: if (chrome.dark) Color(0xFF2A32B0) else Color(0xFF7F89E8)
    val secondarySeed = secondary ?: if (chrome.dark) Color(0xFF7C8A3C) else Color(0xFFC9D89A)
    val spec = remember(primarySeed, secondarySeed, mood, reducedMotion, tint) {
        auroraFor(
            blendToCharcoal(primarySeed, tint),
            blendToCharcoal(secondarySeed, tint),
            mood,
            reducedMotion,
        )
    }
    HomeBackdrop(
        spec = spec,
        artwork = artwork,
        dark = chrome.dark,
        blurRadiusDp = blurRadiusDp,
        parallax = { parallaxPx },
        modifier = modifier,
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
    Column(
        modifier = modifier
            .fillMaxWidth()
            .matteShadow(shape = shape, elevation = 12.dp)
            .clip(shape)
            .background(
                if (chrome.dark) {
                    CharcoalGlass.copy(alpha = backgroundAlpha(0.86f))
                } else {
                    // Solid white card, mirroring the dark theme's near-solid black one.
                    PixelGlass.copy(
                        alpha = backgroundAlpha(
                            (0.94f + contentAlpha * 0.3f).coerceIn(0.94f, 0.98f),
                        ),
                    )
                },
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
            IconButton(onClick = onSettings) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = chrome.ink.copy(alpha = 0.75f),
                )
            }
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

/** Yellow pill with black text, used for the Subsonic user name. */
@Composable
fun UsernamePill(
    name: String,
    modifier: Modifier = Modifier,
    maxWidth: Dp = 108.dp,
    large: Boolean = false,
) {
    Box(
        modifier = modifier
            .widthIn(max = maxWidth)
            .clip(PillShape)
            .background(BrandYellow)
            .padding(
                horizontal = if (large) 12.dp else 8.dp,
                vertical = if (large) 6.dp else 3.dp,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name.uppercase(),
            color = PillInk,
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
fun BrandHeader(
    modifier: Modifier = Modifier,
    onSettings: (() -> Unit)? = null,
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
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(chrome.ink.copy(alpha = 0.08f))
                    
                    .clickable(onClick = onSettings),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = chrome.ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
