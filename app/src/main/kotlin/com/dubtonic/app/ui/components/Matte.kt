package com.dubtonic.app.ui.components

import android.graphics.Bitmap
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.backgroundAlpha
import com.dubtonic.app.ui.chrome.matteShadow
import com.dubtonic.app.ui.chrome.pillOpacity
import com.dubtonic.app.ui.theme.MatteTokens
import kotlin.math.max
import kotlin.random.Random

/**
 * Matte Frost primitives.
 *
 * The surfaces here never draw a white top rim, a specular gradient or a Material ripple flash.
 * Depth comes from a wide, low-alpha ambient shadow, a neutral translucent tint, one hairline
 * and a faint grain that keeps the fill from banding.
 */

/** Ink that sits on a frosted surface. */
@Composable
fun matteInk(): Color = matteInk(isSystemInDarkTheme())

/** Ink for an explicit light/dark frosted surface. */
fun matteInk(dark: Boolean): Color = if (dark) {
    Color.White.copy(alpha = 0.88f)
} else {
    Color(0xFF15171B).copy(alpha = 0.88f)
}

/**
 * Fine grain over a translucent fill. A 96 px noise tile is generated once and repeated, so
 * the cost is a single rect draw per surface.
 */
fun Modifier.matteGrain(alpha: Float = MatteTokens.MatteNoiseFactor): Modifier = drawWithCache {
    val tile = grainTile()
    val brush = ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    onDrawWithContent {
        drawContent()
        drawRect(brush = brush, alpha = alpha)
    }
}

private var grainCache: ImageBitmap? = null

private fun grainTile(): ImageBitmap {
    grainCache?.let { return it }
    val size = 96
    val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val random = Random(0xD0B7)
    for (x in 0 until size) {
        for (y in 0 until size) {
            val value = random.nextInt(256)
            bitmap.setPixel(
                x,
                y,
                (0xFF shl 24) or (value shl 16) or (value shl 8) or value,
            )
        }
    }
    return bitmap.asImageBitmap().also { grainCache = it }
}

/** Spring compression instead of a ripple flash. */
@Composable
fun Modifier.mattePress(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "mattePress",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Heavy frosted card: diffused shadow, matte tint, grain, hairline. Callers place it over the
 * ambient wash; the tint is translucent so the wash reads through without any gloss.
 */
@Composable
fun MatteFrostedCard(
    modifier: Modifier = Modifier,
    shape: Shape = MatteTokens.CardLarge,
    tonalAlpha: Float = 1f,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val fill = MatteTokens.frostedSurface(dark)
    Column(
        modifier = modifier
            .matteShadow(shape, 16.dp)
            .clip(shape)
            .background(
                fill.copy(
                    alpha = backgroundAlpha((fill.alpha * tonalAlpha).coerceIn(0f, 1f)),
                ),
            )
            .matteGrain()
            .border(1.dp, MatteTokens.hairline(dark), shape)
            .padding(contentPadding),
        content = content,
    )
}

/** Small uppercase capsule used for kickers and state badges. */
@Composable
fun MatteHeaderPill(
    text: String,
    modifier: Modifier = Modifier,
    dark: Boolean = isSystemInDarkTheme(),
) {
    val ink = matteInk(dark)
    Box(
        modifier = modifier
            .matteShadow(MatteTokens.PillShape, 4.dp)
            .clip(MatteTokens.PillShape)
            .background(
                MatteTokens.nestedPillTint(dark)
                    .copy(
                        alpha = backgroundAlpha(MatteTokens.nestedPillTint(dark).alpha),
                    )
                    .pillOpacity(LocalPillTransparency.current),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text.uppercase(),
            color = ink.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 1.2.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * Capsule action with a matte vertical gradient, colour-matched soft shadow and a feathered
 * edge. No ripple: a spring compression carries the tap.
 */
@Composable
fun MatteActionPill(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    icon: ImageVector? = null,
    gradientColors: List<Color>? = null,
    shadowColor: Color = Color.Transparent,
    contentColor: Color = matteInk(),
    enabled: Boolean = true,
    dark: Boolean = isSystemInDarkTheme(),
) {
    val fillTop = MatteTokens.nestedPillTint(dark)
    val transparency = LocalPillTransparency.current
    val colors = (gradientColors?.takeIf { it.isNotEmpty() } ?: listOf(fillTop, fillTop))
        .map { it.copy(alpha = backgroundAlpha(it.alpha)).pillOpacity(transparency) }
    val brush: Brush = if (colors.size == 1) {
        SolidColor(colors.first())
    } else {
        Brush.verticalGradient(colors)
    }
    val interaction = remember { MutableInteractionSource() }
    val shape = MatteTokens.PillShape
    Row(
        modifier = modifier
            .mattePress(interaction)
            .matteShadow(shape, 10.dp, color = shadowColor)
            .clip(shape)
            .background(brush)
            .drawWithContent {
                drawContent()
                if (shadowColor.alpha > 0f) {
                    val radius = max(size.width, size.height) * 0.72f
                    drawRect(
                        blendMode = androidx.compose.ui.graphics.BlendMode.SrcAtop,
                        brush = Brush.radialGradient(
                            colors = listOf(Color.Transparent, shadowColor.copy(alpha = 0.16f)),
                            center = Offset(size.width / 2f, size.height / 2f),
                            radius = radius,
                        ),
                    )
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
        }
        Column {
            Text(
                text = title,
                color = contentColor,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = contentColor.copy(alpha = 0.72f),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Square-ish icon capsule for navigation, refresh and menus. */
@Composable
fun MatteIconPill(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
    enabled: Boolean = true,
    contentColor: Color = matteInk(),
    dark: Boolean = isSystemInDarkTheme(),
) {
    val interaction = remember { MutableInteractionSource() }
    val tint = if (enabled) contentColor else contentColor.copy(alpha = 0.32f)
    Box(
        modifier = modifier
            .mattePress(interaction, pressedScale = 0.92f)
            .size(size)
            .clip(MatteTokens.PillShape)
            .background(
                MatteTokens.nestedPillTint(dark)
                    .pillOpacity(LocalPillTransparency.current),
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .semantics { this.contentDescription = contentDescription },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}
