package com.dubtonic.app.feature.library

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * Draws the crosshair target used to jump back to the playing item: two concentric rings
 * crossed by full-width bars with pointed tips. It draws with [LocalContentColor], exactly
 * like a Material [Icon], so it inherits the same theme ink and disabled state as the
 * shuffle icon beside it.
 */
@Composable
fun TargetGlyph(
    modifier: Modifier = Modifier,
) {
    val ink = LocalContentColor.current
    Canvas(modifier.size(24.dp)) {
        val s = size.minDimension
        val center = Offset(size.width / 2f, size.height / 2f)

        // Two concentric rings.
        drawCircle(
            color = ink,
            radius = s * 0.234f,
            center = center,
            style = Stroke(width = s * 0.038f),
        )
        drawCircle(
            color = ink,
            radius = s * 0.126f,
            center = center,
            style = Stroke(width = s * 0.034f),
        )

        // Full-span bars with tapered, pointed ends.
        val halfLength = s * 0.348f
        val halfThickness = s * 0.021f
        val tip = s * 0.040f
        val horizontal = Path().apply {
            moveTo(center.x - halfLength, center.y)
            lineTo(center.x - halfLength + tip, center.y - halfThickness)
            lineTo(center.x + halfLength - tip, center.y - halfThickness)
            lineTo(center.x + halfLength, center.y)
            lineTo(center.x + halfLength - tip, center.y + halfThickness)
            lineTo(center.x - halfLength + tip, center.y + halfThickness)
            close()
        }
        drawPath(horizontal, ink)
        val vertical = Path().apply {
            moveTo(center.x, center.y - halfLength)
            lineTo(center.x + halfThickness, center.y - halfLength + tip)
            lineTo(center.x + halfThickness, center.y + halfLength - tip)
            lineTo(center.x, center.y + halfLength)
            lineTo(center.x - halfThickness, center.y + halfLength - tip)
            lineTo(center.x - halfThickness, center.y - halfLength + tip)
            close()
        }
        drawPath(vertical, ink)
    }
}

/**
 * Top-of-list button that jumps to whatever song, artist or album is playing right
 * now. When nothing in this list matches the playing item it stays visible but dimmed.
 */
@Composable
fun ScrollToPlayingButton(
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.size(40.dp),
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = PillBase,
            contentColor = InkText,
            disabledContainerColor = PillBase,
            disabledContentColor = InkText.copy(alpha = 0.45f),
        ),
    ) {
        TargetGlyph()
    }
}
