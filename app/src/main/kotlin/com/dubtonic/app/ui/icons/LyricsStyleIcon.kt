package com.dubtonic.app.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LyricsRed = Color(0xFFE8453C)
private val LyricsAmber = Color(0xFFF2B900)
private val LyricsPale = Color(0xFFF6D7D4)
private val LyricsCharcoal = Color(0xFF232323)
private val LyricsBlack = Color(0xFF090909)
private val LyricsPaleBlue = Color(0xFFE4EDFF)
private val LyricsGreen = Color(0xFF2AA37C)
private val BarsRing = Color(0xFF6B6F73)
private val BarsRed = Color(0xFFE14B4B)

/**
 * The six lyrics treatments shown in the Looks card. Each style paints its own round tile,
 * so the same composable works as the title-row button, the action-row icon and the editor
 * preview.
 */
@Composable
fun LyricsStyleIcon(
    style: String,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .then(
                if (style == "NOTE") {
                    Modifier.shadow(5.dp, CircleShape)
                } else {
                    Modifier
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val s = this.size.minDimension
            when (style) {
                "BARS" -> drawBarsTile(s)
                "LINES_NOTE" -> drawDefaultLyricsNote(s)
                "LINES_NOTE_OUTLINE" -> {
                    drawCircle(LyricsAmber, radius = s / 2f)
                    drawLinesNote(s, Color.White, outline = true)
                }
                "LINES_NOTE_BLACK" -> {
                    drawCircle(LyricsBlack, radius = s / 2f)
                    drawLinesNote(s, Color.White, outline = true)
                }
                "NOTE" -> {
                    drawCircle(LyricsCharcoal, radius = s / 2f)
                    drawDoubleNote(s, Color.White)
                }
                "NOTE_LYRICS" -> {
                    drawCircle(LyricsRed, radius = s / 2f)
                    drawDoubleNote(s, LyricsPale, verticalOffset = -s * 0.08f)
                }
                else -> {
                    drawCircle(LyricsRed, radius = s / 2f)
                    drawLinesNote(s, Color.White, outline = false)
                }
            }
        }
        if (style == "NOTE_LYRICS") {
            Text(
                text = "Lyrics",
                color = LyricsPale,
                fontSize = (size.value * 0.16f).sp,
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = size * 0.05f),
            )
        }
    }
}

/** Default lyrics icon: pale blue disc, black ring, text lines and a green-note eighth note. */
private fun DrawScope.drawDefaultLyricsNote(s: Float) {
    val centre = Offset(s / 2f, s / 2f)
    val ringWidth = s * 0.048f
    drawCircle(LyricsPaleBlue, radius = s * 0.47f, center = centre)
    drawCircle(
        color = LyricsBlack,
        radius = s * 0.455f,
        center = centre,
        style = Stroke(width = ringWidth),
    )
    val lineStroke = s * 0.052f
    val lineStart = s * 0.20f
    listOf(
        0.33f to 0.62f,
        0.42f to 0.62f,
        0.51f to 0.50f,
        0.60f to 0.42f,
    ).forEach { (y, endX) ->
        drawLine(
            color = LyricsBlack,
            start = Offset(lineStart, s * y),
            end = Offset(s * endX, s * y),
            strokeWidth = lineStroke,
            cap = StrokeCap.Round,
        )
    }
    val noteStroke = s * 0.056f
    val stemX = s * 0.72f
    val stemTop = s * 0.22f
    val stemBottom = s * 0.62f
    drawLine(
        color = LyricsBlack,
        start = Offset(stemX, stemTop),
        end = Offset(stemX, stemBottom),
        strokeWidth = noteStroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = LyricsBlack,
        start = Offset(stemX, stemTop),
        end = Offset(s * 0.84f, s * 0.30f),
        strokeWidth = noteStroke,
        cap = StrokeCap.Round,
    )
    val head = Offset(s * 0.67f, s * 0.65f)
    drawCircle(LyricsBlack, radius = s * 0.105f, center = head)
    drawCircle(LyricsGreen, radius = s * 0.062f, center = head)
}

private fun DrawScope.drawBarsTile(s: Float) {
    drawCircle(
        color = BarsRing,
        radius = s / 2f - s * 0.025f,
        style = Stroke(width = s * 0.055f),
    )
    for (index in 0..2) {
        val y = s * (0.39f + index * 0.11f)
        drawLine(
            color = BarsRed,
            start = Offset(s * 0.26f, y),
            end = Offset(s * 0.74f, y),
            strokeWidth = s * 0.055f,
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawLinesNote(s: Float, color: Color, outline: Boolean) {
    val stroke = s * 0.045f
    for (index in 0..3) {
        val top = s * (0.34f + index * 0.095f)
        drawRoundRect(
            color = color,
            topLeft = Offset(s * 0.15f, top),
            size = Size(s * 0.34f, s * 0.052f),
            cornerRadius = CornerRadius(s * 0.026f),
            style = if (outline) Stroke(stroke) else Fill,
        )
    }
    // Stem and flag.
    drawLine(
        color = color,
        start = Offset(s * 0.66f, s * 0.26f),
        end = Offset(s * 0.66f, s * 0.68f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    val flag = Path().apply {
        moveTo(s * 0.66f, s * 0.26f)
        cubicTo(s * 0.84f, s * 0.28f, s * 0.86f, s * 0.45f, s * 0.72f, s * 0.53f)
    }
    drawPath(path = flag, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    drawOval(
        color = color,
        topLeft = Offset(s * 0.52f, s * 0.59f),
        size = Size(s * 0.17f, s * 0.14f),
        style = if (outline) Stroke(stroke) else Fill,
    )
}

private fun DrawScope.drawDoubleNote(
    s: Float,
    color: Color,
    verticalOffset: Float = 0f,
) {
    val stroke = s * 0.045f
    val leftX = s * 0.43f
    val rightX = s * 0.75f
    val top = s * 0.28f + verticalOffset
    val bottom = s * 0.70f + verticalOffset
    drawLine(
        color = color,
        start = Offset(leftX, top),
        end = Offset(leftX, bottom),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(rightX, top + s * 0.05f),
        end = Offset(rightX, bottom + s * 0.05f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(leftX, top),
        end = Offset(rightX, top + s * 0.05f),
        strokeWidth = s * 0.09f,
        cap = StrokeCap.Round,
    )
    drawOval(
        color = color,
        topLeft = Offset(s * 0.23f, bottom - s * 0.02f),
        size = Size(s * 0.22f, s * 0.15f),
    )
    drawOval(
        color = color,
        topLeft = Offset(s * 0.55f, bottom + s * 0.03f),
        size = Size(s * 0.22f, s * 0.15f),
    )
}
