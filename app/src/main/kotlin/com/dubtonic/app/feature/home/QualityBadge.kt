package com.dubtonic.app.feature.home

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.ui.chrome.LocalChrome

/**
 * Quality-lens plates matching the supplied marks:
 *  - LOSSLESS: glossy black plate, thick neon rim, reflected highlight bar across the top,
 *    the overlapping wave ribbon and a glowing uppercase LOSSLESS.
 *  - Hi-Res: bright gold plate with the Hi-Res Audio lockup centred: black "Hi-Res" above a
 *    black field whose top edge dips, carrying gold letter-spaced AUDIO.
 *  - LOSSY: warm grey plate, soft red rim, circled mp3 and LOSSY.
 *
 * Every Text sets its own lineHeight: the inherited body style's 24sp line box is what made
 * the Hi-Res lockup overflow its plate and clip AUDIO.
 */
@Composable
internal fun QualityBadge(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = QualityBadgeStyle.of(label)
    val shape = RoundedCornerShape(percent = 50)
    val chrome = LocalChrome.current

    // On the light wall the plate inks are too low-contrast as text, so the count goes black.
    val numberColor = if (chrome.dark) style.ink else chrome.ink

    val scale by animateFloatAsState(
        targetValue = if (selected) 1f else 0.95f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow),
        label = "qualityBadgeScale",
    )
    val halo = if (selected) style.haloStrong else style.halo

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .drawBehind {
                    val radius = size.width * 0.66f
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                style.glow.copy(alpha = halo),
                                style.glow.copy(alpha = halo * 0.3f),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = radius,
                        ),
                        radius = radius,
                        center = center,
                    )
                }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                    alpha = if (selected) 1f else 0.84f
                }
                .clip(shape)
                .background(style.body)
                
                .clickable(onClickLabel = "Show $label tracks") { onClick() }
                .semantics { contentDescription = "$label, $count tracks" },
            contentAlignment = Alignment.Center,
        ) {
            when (style) {
                QualityBadgeStyle.LOSSLESS -> {
                    LosslessGloss()
                    LosslessFace()
                }
                QualityBadgeStyle.HI_RES -> HiResFace()
                QualityBadgeStyle.LOSSY -> {
                    LossySheen()
                    LossyFace()
                }
            }
        }

        Text(
            text = count.toString(),
            color = numberColor.copy(alpha = if (selected) 1f else 0.8f),
            fontSize = 12.sp,
            lineHeight = 14.sp,
            fontWeight = FontWeight.Medium,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.5.sp,
            maxLines = 1,
        )
    }
}

/** Reflection bar across the top of the black plate, as in the supplied lossless mark. */
@Composable
private fun LosslessGloss() {
    Canvas(Modifier.fillMaxSize()) {
        val inset = size.width * 0.065f
        val top = size.height * 0.10f
        val barHeight = size.height * 0.13f
        drawRoundRect(
            brush = Brush.verticalGradient(
                listOf(Color(0xFFD6D6D6).copy(alpha = 0.55f), Color(0xFF6E6E6E).copy(alpha = 0.18f)),
                startY = top,
                endY = top + barHeight,
            ),
            topLeft = Offset(inset, top),
            size = Size(size.width - inset * 2f, barHeight),
            cornerRadius = CornerRadius(barHeight / 2f),
        )
    }
}

/** Soft top sheen for the light plate. */
@Composable
private fun LossySheen() {
    Canvas(Modifier.fillMaxSize()) {
        drawRect(
            brush = Brush.verticalGradient(
                0f to Color.White.copy(alpha = 0.28f),
                0.38f to Color.White.copy(alpha = 0.02f),
                0.42f to Color.Transparent,
                1f to Color.Transparent,
            ),
        )
    }
}

/** Wave ribbon plus the glowing uppercase wordmark, sized to fill the plate. */
@Composable
private fun LosslessFace() {
    val ink = QualityBadgeStyle.LOSSLESS.ink
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 5.dp),
    ) {
        // Keep the wordmark as large as the plate allows: the glyph and the gap are fixed,
        // the rest is text. 5.2 is the width of "LOSSLESS" per sp in the default face.
        val available = (maxWidth - 21.dp - 4.dp).value
        val typeSize = (available / 5.2f).coerceIn(9f, 13.5f).sp
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            LosslessWave(ink)
            Spacer(Modifier.width(4.dp))
            Text(
                text = "LOSSLESS",
                color = ink,
                fontSize = typeSize,
                lineHeight = (typeSize.value * 1.08f).sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.5.sp,
                style = LocalTextStyle.current.copy(
                    shadow = Shadow(
                        color = ink.copy(alpha = 0.9f),
                        offset = Offset.Zero,
                        blurRadius = 12f,
                    ),
                ),
                maxLines = 1,
                overflow = TextOverflow.Clip,
            )
        }
    }
}

/**
 * The overlapping ribbon mark: three strokes, each rising from the lower left, cresting,
 * then sweeping down and flicking back up. Offsets are horizontal so they read as a bundle.
 */
@Composable
private fun LosslessWave(color: Color) {
    Canvas(Modifier.size(width = 21.dp, height = 11.dp)) {
        val height = size.height
        val ribbonWidth = 14.dp.toPx()
        val stroke = Stroke(
            width = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
            join = StrokeJoin.Round,
        )
        repeat(3) { index ->
            val dx = index * 3.5.dp.toPx()
            val ribbon = Path().apply {
                moveTo(dx, height * 0.95f)
                cubicTo(
                    dx + ribbonWidth * 0.10f, height * 0.55f,
                    dx + ribbonWidth * 0.14f, height * 0.05f,
                    dx + ribbonWidth * 0.26f, height * 0.05f,
                )
                cubicTo(
                    dx + ribbonWidth * 0.38f, height * 0.05f,
                    dx + ribbonWidth * 0.40f, height * 0.55f,
                    dx + ribbonWidth * 0.62f, height * 0.85f,
                )
                cubicTo(
                    dx + ribbonWidth * 0.72f, height * 0.98f,
                    dx + ribbonWidth * 0.78f, height * 0.70f,
                    dx + ribbonWidth * 0.85f, height * 0.55f,
                )
            }
            drawPath(ribbon, color, style = stroke)
        }
    }
}

/**
 * Hi-Res Audio lockup in a fixed frame: black "Hi-Res" on top, the dipping black field with
 * gold AUDIO beneath. Fixed sizes keep it inside the plate at every font scale.
 */
@Composable
private fun HiResFace() {
    val gold = QualityBadgeStyle.HI_RES.ink
    Box(Modifier.size(width = 46.dp, height = 27.dp)) {
        Text(
            text = "Hi-Res",
            color = Color(0xFF141414),
            fontSize = 9.5.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = (-0.2).sp,
            maxLines = 1,
            modifier = Modifier.align(Alignment.TopCenter),
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .size(width = 30.dp, height = 13.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val dip = size.height * 0.24f
                val field = Path().apply {
                    moveTo(0f, 0f)
                    quadraticBezierTo(size.width / 2f, dip, size.width, 0f)
                    lineTo(size.width, size.height)
                    lineTo(0f, size.height)
                    close()
                }
                drawPath(field, Color(0xFF0B0B0B))
            }
            Text(
                text = "AUDIO",
                color = gold,
                fontSize = 5.6.sp,
                lineHeight = 6.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                maxLines = 1,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Warm grey plate, soft red rim, circled mp3 mark and the LOSSY wordmark. */
@Composable
private fun LossyFace() {
    val ink = QualityBadgeStyle.LOSSY.ink
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Mp3Mark(ink)
        Spacer(Modifier.width(5.dp))
        Text(
            text = "LOSSY",
            color = ink,
            fontSize = 10.sp,
            lineHeight = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.4.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The circled "mp3" mark. */
@Composable
private fun Mp3Mark(color: Color) {
    Box(
        modifier = Modifier
            .size(20.dp)
            ,
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "mp3",
            color = color,
            fontSize = 7.5.sp,
            lineHeight = 8.sp,
            fontStyle = FontStyle.Italic,
            fontWeight = FontWeight.Black,
            maxLines = 1,
        )
    }
}

private enum class QualityBadgeStyle(
    val body: Brush,
    val rim: Brush,
    val rimWidth: Dp,
    val ink: Color,
    val glow: Color,
    val halo: Float,
    val haloStrong: Float,
) {
    LOSSLESS(
        body = Brush.verticalGradient(listOf(Color(0xFF080907), Color(0xFF020302))),
        rim = Brush.horizontalGradient(
            listOf(Color(0xFF9CF7B5), Color(0xFF3FCB66), Color(0xFF9CF7B5)),
        ),
        rimWidth = 1.8.dp,
        ink = Color(0xFF7BF294),
        glow = Color(0xFF2FD158),
        halo = 0.30f,
        haloStrong = 0.44f,
    ),
    HI_RES(
        body = Brush.verticalGradient(
            0f to Color(0xFFF6D98F),
            0.16f to Color(0xFFEBC766),
            0.50f to Color(0xFFDDAF4C),
            0.84f to Color(0xFFE9C266),
            1f to Color(0xFFC99A3C),
        ),
        rim = Brush.horizontalGradient(
            listOf(Color(0xFFC79B44), Color(0xFF7B5816), Color(0xFFC79B44)),
        ),
        rimWidth = 1.2.dp,
        ink = Color(0xFFF1CE7C),
        glow = Color(0xFFE0AE4A),
        halo = 0.16f,
        haloStrong = 0.26f,
    ),
    LOSSY(
        body = Brush.verticalGradient(listOf(Color(0xFFF3F1EE), Color(0xFFD8D4CF))),
        rim = Brush.horizontalGradient(
            listOf(Color(0xFFE9A8A3), Color(0xFFB24B45), Color(0xFFE9A8A3)),
        ),
        rimWidth = 1.8.dp,
        ink = Color(0xFFA32B2B),
        glow = Color(0xFFC05A54),
        halo = 0.10f,
        haloStrong = 0.16f,
    ),
    ;

    companion object {
        fun of(label: String): QualityBadgeStyle = when {
            label.startsWith("Hi-Res", ignoreCase = true) -> HI_RES
            label.startsWith("Lossless", ignoreCase = true) -> LOSSLESS
            else -> LOSSY
        }
    }
}
