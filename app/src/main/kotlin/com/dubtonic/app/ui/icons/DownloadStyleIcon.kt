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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val DownloadGreen = Color(0xFF1BAE73)
private val DownloadBlueTop = Color(0xFF16C6E8)
private val DownloadBlueBottom = Color(0xFF2D6BFF)
private val DownloadCoralTop = Color(0xFFFF6B5E)
private val DownloadCoralBottom = Color(0xFFE8455A)
private val DownloadBlack = Color(0xFF090909)

/**
 * The five download treatments offered in the Looks card. The coloured circle is part of the
 * icon, so the same composable works as the action-row button, the cache row and the editor
 * preview.
 */
@Composable
fun DownloadStyleIcon(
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
                "GREEN" -> {
                    drawCircle(DownloadGreen, radius = s / 2f)
                    drawDownloadGlyph(s, Color.White)
                }
                "BLUE" -> {
                    drawCircle(
                        brush = Brush.linearGradient(
                            listOf(DownloadBlueTop, DownloadBlueBottom),
                        ),
                        radius = s / 2f,
                    )
                    drawDownloadGlyph(s, Color.White)
                }
                "BLUE_OUTLINE" -> {
                    drawBlueCircle(s)
                    drawDownloadGlyph(s, Color(0xFFE85050), outline = true)
                }
                "BLUE_RED" -> {
                    drawBlueCircle(s)
                    drawDownloadGlyph(
                        s = s,
                        brush = Brush.linearGradient(
                            listOf(DownloadCoralTop, DownloadCoralBottom),
                        ),
                    )
                }
                "BLACK" -> {
                    drawCircle(DownloadBlack, radius = s / 2f)
                    drawDownloadGlyph(s, Color.White)
                }
                else -> {
                    drawBlueCircle(s)
                    drawDownloadGlyph(s, Color.White)
                }
            }
        }
    }
}

private fun DrawScope.drawBlueCircle(s: Float) {
    drawCircle(
        brush = Brush.linearGradient(listOf(DownloadBlueTop, DownloadBlueBottom)),
        radius = s / 2f,
    )
}

private fun DrawScope.drawDownloadGlyph(
    s: Float,
    color: Color,
    outline: Boolean = false,
) {
    if (outline) {
        drawGlyph(s, Color.Black, s * 0.15f)
    }
    drawGlyph(s, color, s * 0.08f)
}

private fun DrawScope.drawDownloadGlyph(
    s: Float,
    brush: Brush,
    outline: Boolean = false,
) {
    if (outline) drawGlyph(s, Color.Black, s * 0.15f)
    drawGlyph(s, brush, s * 0.08f)
}

private fun DrawScope.drawGlyph(s: Float, color: Color, strokeWidth: Float) {
    val cap = StrokeCap.Round
    val join = StrokeJoin.Round
    // Arrow stem.
    drawLine(
        color = color,
        start = Offset(s * 0.50f, s * 0.22f),
        end = Offset(s * 0.50f, s * 0.55f),
        strokeWidth = strokeWidth,
        cap = cap,
    )
    // Arrow head.
    drawLine(
        color = color,
        start = Offset(s * 0.36f, s * 0.43f),
        end = Offset(s * 0.50f, s * 0.57f),
        strokeWidth = strokeWidth,
        cap = cap,
    )
    drawLine(
        color = color,
        start = Offset(s * 0.64f, s * 0.43f),
        end = Offset(s * 0.50f, s * 0.57f),
        strokeWidth = strokeWidth,
        cap = cap,
    )
    // Tray.
    val tray = androidx.compose.ui.graphics.Path().apply {
        moveTo(s * 0.25f, s * 0.60f)
        lineTo(s * 0.25f, s * 0.80f)
        lineTo(s * 0.75f, s * 0.80f)
        lineTo(s * 0.75f, s * 0.60f)
    }
    drawPath(
        path = tray,
        color = color,
        style = Stroke(width = strokeWidth, cap = cap, join = join),
    )
}

private fun DrawScope.drawGlyph(s: Float, brush: Brush, strokeWidth: Float) {
    val cap = StrokeCap.Round
    val join = StrokeJoin.Round
    drawLine(
        brush = brush,
        start = Offset(s * 0.50f, s * 0.22f),
        end = Offset(s * 0.50f, s * 0.55f),
        strokeWidth = strokeWidth,
        cap = cap,
    )
    drawLine(
        brush = brush,
        start = Offset(s * 0.36f, s * 0.43f),
        end = Offset(s * 0.50f, s * 0.57f),
        strokeWidth = strokeWidth,
        cap = cap,
    )
    drawLine(
        brush = brush,
        start = Offset(s * 0.64f, s * 0.43f),
        end = Offset(s * 0.50f, s * 0.57f),
        strokeWidth = strokeWidth,
        cap = cap,
    )
    val tray = androidx.compose.ui.graphics.Path().apply {
        moveTo(s * 0.25f, s * 0.60f)
        lineTo(s * 0.25f, s * 0.80f)
        lineTo(s * 0.75f, s * 0.80f)
        lineTo(s * 0.75f, s * 0.60f)
    }
    drawPath(
        path = tray,
        brush = brush,
        style = Stroke(width = strokeWidth, cap = cap, join = join),
    )
}
