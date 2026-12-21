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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

private val MoreBlue = Color(0xFF0B7BF5)
private val MoreBlueRing = Color(0xFF3B82F6)
private val MoreDarkBlue = Color(0xFF0B3D91)
private val MoreLightBlue = Color(0xFF6EA8FF)
private val MoreRingGray = Color(0xFF4A4A4A)
private val MoreInk = Color(0xFF0B0B0B)

/**
 * The five three-dot treatments offered in the Looks card. The coloured circle or ring is
 * part of the glyph, so the same composable works as the action-row menu button and the
 * editor preview.
 */
@Composable
fun MoreStyleIcon(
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
                "RING_BLUE" -> {
                    drawCircle(Color(0xFFF1F2F4), radius = s / 2f)
                    drawCircle(
                        color = MoreRingGray,
                        radius = s / 2f - s * 0.03f,
                        style = Stroke(width = s * 0.05f),
                    )
                    drawDots(s, MoreBlue, filled = true)
                }
                "BLUE_RING" -> {
                    drawCircle(Color.White, radius = s / 2f)
                    drawCircle(
                        color = MoreBlueRing,
                        radius = s / 2f - s * 0.03f,
                        style = Stroke(width = s * 0.05f),
                    )
                    drawDots(s, MoreBlueRing, filled = true)
                }
                "OUTLINE" -> {
                    drawCircle(Color.White, radius = s / 2f)
                    drawCircle(
                        color = MoreInk,
                        radius = s / 2f - s * 0.025f,
                        style = Stroke(width = s * 0.045f),
                    )
                    drawDots(s, MoreInk, filled = false)
                }
                "BLACK" -> {
                    drawCircle(MoreInk, radius = s / 2f)
                    drawDots(s, Color.White, filled = true)
                }
                "BLUE" -> {
                    drawCircle(MoreDarkBlue, radius = s / 2f)
                    drawDots(s, MoreLightBlue, filled = true)
                }
                else -> {
                    drawCircle(MoreDarkBlue, radius = s / 2f)
                    drawDots(s, MoreLightBlue, filled = true)
                }
            }
        }
    }
}

private fun DrawScope.drawDots(s: Float, color: Color, filled: Boolean) {
    val radius = s * 0.072f
    for (index in 0..2) {
        val y = s * (0.34f + index * 0.16f)
        if (filled) {
            drawCircle(color = color, radius = radius, center = androidx.compose.ui.geometry.Offset(s * 0.5f, y))
        } else {
            drawCircle(
                color = color,
                radius = radius,
                center = androidx.compose.ui.geometry.Offset(s * 0.5f, y),
                style = Stroke(width = s * 0.035f),
            )
        }
    }
}
