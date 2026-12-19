package com.dubtonic.app.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The USB trident, drawn as the bold mark the app wears for a DAC rather than the thin
 * Material glyph: a filled triangle head, a heavy stem, a round and a square branch, and the
 * round foot.
 *
 * Every point is normalised to the square the mark is drawn in, so the same drawing stays
 * crisp in the 22 dp badge tile and in a 42 dp device avatar.
 */
@Composable
fun UsbMark(
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier.size(size)) { drawUsbTrident(tint) }
}

/** Shared drawing so the output glyphs and the badge tile cannot drift apart. */
fun DrawScope.drawUsbTrident(tint: Color) {
    val w = size.minDimension
    val stroke = w * 0.052f

    // Stem, from under the head into the foot, and the filled head.
    drawLine(
        color = tint,
        start = Offset(w * 0.5f, w * 0.30f),
        end = Offset(w * 0.5f, w * 0.88f),
        strokeWidth = stroke,
        cap = StrokeCap.Butt,
    )
    val head = Path().apply {
        moveTo(w * 0.5f, w * 0.09f)
        lineTo(w * 0.588f, w * 0.302f)
        lineTo(w * 0.412f, w * 0.302f)
        close()
    }
    drawPath(head, tint)
    drawCircle(tint, radius = w * 0.098f, center = Offset(w * 0.5f, w * 0.845f))

    // Left branch: round terminal, stub, then the diagonal into the stem.
    drawCircle(tint, radius = w * 0.056f, center = Offset(w * 0.335f, w * 0.425f))
    val left = Path().apply {
        moveTo(w * 0.335f, w * 0.455f)
        lineTo(w * 0.335f, w * 0.56f)
        lineTo(w * 0.5f, w * 0.70f)
    }
    drawPath(left, tint, style = Stroke(stroke, cap = StrokeCap.Butt, join = StrokeJoin.Round))

    // Right branch: square terminal, stub, then the diagonal into the stem.
    drawRect(
        color = tint,
        topLeft = Offset(w * 0.60f, w * 0.317f),
        size = Size(w * 0.11f, w * 0.11f),
    )
    val right = Path().apply {
        moveTo(w * 0.655f, w * 0.41f)
        lineTo(w * 0.655f, w * 0.50f)
        lineTo(w * 0.5f, w * 0.595f)
    }
    drawPath(right, tint, style = Stroke(stroke, cap = StrokeCap.Butt, join = StrokeJoin.Round))
}
