package com.dubtonic.app.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Compact YouTube Music mark: glossy red field, white ring, white play triangle. */
@Composable
fun YtMusicMark(
    size: Dp = 18.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.size(size)) {
        val width = this.size.width
        val height = this.size.height
        val extent = this.size.minDimension
        val center = Offset(width / 2f, height / 2f)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFFFF4A3D), Color(0xFFE50914), Color(0xFFB00020)),
                center = Offset(width * 0.38f, height * 0.30f),
                radius = extent * 0.85f,
            ),
            radius = extent / 2f,
            center = center,
        )
        drawCircle(
            color = Color.White.copy(alpha = 0.92f),
            radius = extent * 0.37f,
            center = center,
            style = Stroke(width = extent * 0.07f),
        )
        val play = Path().apply {
            moveTo(width * 0.41f, height * 0.32f)
            lineTo(width * 0.41f, height * 0.68f)
            lineTo(width * 0.70f, height * 0.50f)
            close()
        }
        drawPath(play, Color.White)
    }
}
