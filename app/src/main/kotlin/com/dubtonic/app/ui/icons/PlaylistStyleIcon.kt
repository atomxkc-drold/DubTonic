package com.dubtonic.app.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val PlaylistLightBlue = Color(0xFFDCE6F7)
private val PlaylistGreen = Color(0xFF2ECC71)
private val PlaylistGreenSoft = Color(0xFFD6F5CF)
private val PlaylistGreenInk = Color(0xFF4CBB4C)
private val PlaylistBlue = Color(0xFF2F80ED)
private val PlaylistPurple = Color(0xFF9B51E0)
private val PlaylistInk = Color(0xFF0B0B0B)
private val PlaylistDark = Color(0xFF2B2E3A)
private val PlaylistMint = Color(0xFFA8EFB0)

/**
 * The seven add-to-playlist treatments offered in the Looks card. The coloured circle is part
 * of the glyph, so the same composable fills the action-row button and the editor preview.
 */
@Composable
fun PlaylistStyleIcon(
    style: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = this.size.minDimension
            when (style) {
                "NOTE" -> {
                    drawCircle(PlaylistLightBlue, radius = s / 2f)
                    drawCircle(PlaylistInk, radius = s / 2f - s * 0.02f, style = Stroke(s * 0.045f))
                    drawLines(s, PlaylistInk, count = 4)
                    drawNote(s, stem = PlaylistInk, head = Color(0xFF3DBE8B))
                }
                "GREEN_NOTE" -> {
                    drawCircle(PlaylistGreenSoft, radius = s / 2f)
                    drawLines(s, PlaylistGreenInk, count = 3)
                    drawNote(s, stem = PlaylistGreenInk, head = PlaylistGreenInk)
                }
                "SPLIT_PLUS" -> {
                    drawSplitCircle(s)
                    drawLines(s, PlaylistDark, count = 3)
                    drawPlusBadge(s, badgeTop = Color(0xFFFFB13B), badgeBottom = Color(0xFFF04444))
                }
                "WHITE_PLUS" -> {
                    drawCircle(PlaylistGreen, radius = s / 2f)
                    drawLines(s, Color.White, count = 4)
                    drawPlus(s, Color.White, cx = 0.70f, cy = 0.72f, arm = 0.13f, stroke = s * 0.07f)
                }
                "BLUE_PLUS" -> {
                    drawCircle(PlaylistMint, radius = s / 2f)
                    clipPath(circlePath(s)) {
                        drawPath(
                            path = Path().apply {
                                moveTo(0f, s * 0.55f)
                                lineTo(s * 0.55f, 0f)
                                lineTo(s, 0f)
                                lineTo(s, s * 0.55f)
                                lineTo(s * 0.55f, s)
                                lineTo(0f, s)
                                close()
                            },
                            color = Color(0xFF7CDD8A),
                        )
                    }
                    drawLines(s, PlaylistBlue, count = 4)
                    drawPlus(s, PlaylistPurple, cx = 0.72f, cy = 0.74f, arm = 0.13f, stroke = s * 0.075f)
                }
                "BLACK_PLUS" -> {
                    drawCircle(PlaylistInk, radius = s / 2f)
                    drawLines(s, Color.White, count = 3)
                    drawPlus(s, Color.White, cx = 0.70f, cy = 0.72f, arm = 0.13f, stroke = s * 0.07f)
                }
                "OUTLINE_PLUS" -> {
                    drawCircle(Color.White, radius = s / 2f)
                    drawCircle(PlaylistInk, radius = s / 2f - s * 0.025f, style = Stroke(s * 0.045f))
                    drawLines(s, PlaylistInk, count = 3)
                    drawCircle(
                        color = Color.White,
                        radius = s * 0.22f,
                        center = Offset(s * 0.72f, s * 0.72f),
                    )
                    drawCircle(
                        color = PlaylistInk,
                        radius = s * 0.22f,
                        center = Offset(s * 0.72f, s * 0.72f),
                        style = Stroke(s * 0.04f),
                    )
                    drawPlus(
                        s = s,
                        color = PlaylistInk,
                        cx = 0.72f,
                        cy = 0.72f,
                        arm = 0.10f,
                        stroke = s * 0.05f,
                    )
                }
                else -> {
                    drawCircle(PlaylistGreen, radius = s / 2f)
                    drawLines(s, Color.White, count = 4)
                    drawPlus(s, Color.White, cx = 0.70f, cy = 0.72f, arm = 0.13f, stroke = s * 0.07f)
                }
            }
        }
    }
}

private fun circlePath(s: Float): Path = Path().apply {
    addOval(androidx.compose.ui.geometry.Rect(0f, 0f, s, s))
}

private fun DrawScope.drawSplitCircle(s: Float) {
    drawCircle(Color(0xFF0FC97A), radius = s / 2f)
    clipPath(circlePath(s)) {
        drawRect(
            color = Color(0xFF00B894),
            topLeft = Offset(s / 2f, 0f),
            size = Size(s / 2f, s),
        )
    }
}

private fun DrawScope.drawLines(s: Float, color: Color, count: Int) {
    repeat(count) { index ->
        val y = s * (0.34f + index * 0.105f)
        drawLine(
            color = color,
            start = Offset(s * 0.18f, y),
            end = Offset(s * 0.55f, y),
            strokeWidth = s * 0.055f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawNote(s: Float, stem: Color, head: Color) {
    val stroke = s * 0.05f
    drawLine(
        color = stem,
        start = Offset(s * 0.64f, s * 0.26f),
        end = Offset(s * 0.64f, s * 0.68f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    val flag = Path().apply {
        moveTo(s * 0.64f, s * 0.26f)
        cubicTo(s * 0.82f, s * 0.28f, s * 0.84f, s * 0.45f, s * 0.71f, s * 0.52f)
    }
    drawPath(flag, stem, style = Stroke(stroke, cap = StrokeCap.Round))
    drawOval(
        color = head,
        topLeft = Offset(s * 0.51f, s * 0.59f),
        size = Size(s * 0.17f, s * 0.14f),
    )
}

private fun DrawScope.drawPlus(
    s: Float,
    color: Color,
    cx: Float,
    cy: Float,
    arm: Float,
    stroke: Float,
) {
    drawLine(
        color = color,
        start = Offset(s * (cx - arm), s * cy),
        end = Offset(s * (cx + arm), s * cy),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(s * cx, s * (cy - arm)),
        end = Offset(s * cx, s * (cy + arm)),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

private fun DrawScope.drawPlusBadge(
    s: Float,
    badgeTop: Color,
    badgeBottom: Color,
) {
    val center = Offset(s * 0.74f, s * 0.74f)
    val radius = s * 0.23f
    drawCircle(badgeTop, radius = radius, center = center)
    clipPath(Path().apply {
        addOval(
            androidx.compose.ui.geometry.Rect(
                center.x - radius,
                center.y - radius,
                center.x + radius,
                center.y + radius,
            ),
        )
    }) {
        drawRect(
            color = badgeBottom,
            topLeft = Offset(center.x, center.y - radius),
            size = Size(radius, radius * 2f),
        )
    }
    drawPlus(
        s = s,
        color = Color.White,
        cx = 0.74f,
        cy = 0.74f,
        arm = 0.12f,
        stroke = s * 0.06f,
    )
}
