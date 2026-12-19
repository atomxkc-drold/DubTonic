package com.dubtonic.app.ui.icons

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dubtonic.app.playback.OutputKind

/**
 * Filled product silhouettes for the audio output kinds: earbuds, over-ears, a portable
 * speaker, a car and a phone. Material's core pack has no earbud/car glyphs and the
 * extended pack is not worth its size for a handful of paths, so these are drawn here in
 * the same visual language as the rest of the player icons.
 *
 * Interior details (grilles, windows, ear pads) are painted with a translucent dark tone,
 * which reads as a cut-out on the dark output chip.
 */
@Composable
fun OutputKindGlyph(
    kind: OutputKind,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
) {
    Canvas(modifier.then(Modifier.size(size))) {
        val w = this.size.width
        val h = this.size.height
        val cut = Color.Black.copy(alpha = 0.38f)
        when (kind) {
            OutputKind.EARBUDS -> {
                val budRadius = w * 0.115f
                val stem = Size(w * 0.09f, h * 0.30f)
                val stemRadius = CornerRadius(w * 0.045f, w * 0.045f)

                val leftPivot = Offset(w * 0.36f, h * 0.34f)
                rotate(-18f, leftPivot) {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.315f, h * 0.36f),
                        size = stem,
                        cornerRadius = stemRadius,
                    )
                }
                drawCircle(tint, budRadius, leftPivot)
                drawCircle(cut, w * 0.04f, Offset(w * 0.30f, h * 0.30f))

                val rightPivot = Offset(w * 0.64f, h * 0.34f)
                rotate(18f, rightPivot) {
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(w * 0.595f, h * 0.36f),
                        size = stem,
                        cornerRadius = stemRadius,
                    )
                }
                drawCircle(tint, budRadius, rightPivot)
                drawCircle(cut, w * 0.04f, Offset(w * 0.70f, h * 0.30f))
            }

            OutputKind.HEADPHONES, OutputKind.WIRED -> {
                drawArc(
                    color = tint,
                    startAngle = 198f,
                    sweepAngle = 144f,
                    useCenter = false,
                    style = Stroke(width = w * 0.11f, cap = StrokeCap.Round),
                    topLeft = Offset(w * 0.08f, h * 0.12f),
                    size = Size(w * 0.84f, h * 0.84f),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.04f, h * 0.48f),
                    size = Size(w * 0.25f, h * 0.38f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.71f, h * 0.48f),
                    size = Size(w * 0.25f, h * 0.38f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                )
                drawRoundRect(
                    color = cut,
                    topLeft = Offset(w * 0.10f, h * 0.55f),
                    size = Size(w * 0.13f, h * 0.23f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                )
                drawRoundRect(
                    color = cut,
                    topLeft = Offset(w * 0.77f, h * 0.55f),
                    size = Size(w * 0.13f, h * 0.23f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                )
            }

            OutputKind.SPEAKER, OutputKind.OTHER -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.26f, h * 0.06f),
                    size = Size(w * 0.48f, h * 0.88f),
                    cornerRadius = CornerRadius(w * 0.11f, w * 0.11f),
                )
                drawCircle(cut, w * 0.17f, Offset(w * 0.50f, h * 0.41f))
                drawCircle(cut, w * 0.085f, Offset(w * 0.50f, h * 0.74f))
                drawCircle(Color.White.copy(alpha = 0.85f), w * 0.022f, Offset(w * 0.50f, h * 0.15f))
            }

            OutputKind.CAR -> {
                val body = Path().apply {
                    moveTo(w * 0.07f, h * 0.64f)
                    lineTo(w * 0.16f, h * 0.46f)
                    quadraticBezierTo(w * 0.21f, h * 0.37f, w * 0.31f, h * 0.36f)
                    lineTo(w * 0.69f, h * 0.36f)
                    quadraticBezierTo(w * 0.79f, h * 0.37f, w * 0.84f, h * 0.46f)
                    lineTo(w * 0.93f, h * 0.64f)
                    lineTo(w * 0.93f, h * 0.73f)
                    lineTo(w * 0.07f, h * 0.73f)
                    close()
                }
                drawPath(body, tint)
                val windows = Path().apply {
                    moveTo(w * 0.28f, h * 0.38f)
                    lineTo(w * 0.46f, h * 0.38f)
                    lineTo(w * 0.46f, h * 0.52f)
                    lineTo(w * 0.21f, h * 0.52f)
                    close()
                    moveTo(w * 0.52f, h * 0.38f)
                    lineTo(w * 0.72f, h * 0.38f)
                    lineTo(w * 0.79f, h * 0.52f)
                    lineTo(w * 0.52f, h * 0.52f)
                    close()
                }
                drawPath(windows, cut)
                drawCircle(tint, w * 0.10f, Offset(w * 0.28f, h * 0.73f))
                drawCircle(tint, w * 0.10f, Offset(w * 0.72f, h * 0.73f))
                drawCircle(cut, w * 0.04f, Offset(w * 0.28f, h * 0.73f))
                drawCircle(cut, w * 0.04f, Offset(w * 0.72f, h * 0.73f))
            }

            OutputKind.PHONE -> {
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.30f, h * 0.06f),
                    size = Size(w * 0.40f, h * 0.88f),
                    cornerRadius = CornerRadius(w * 0.10f, w * 0.10f),
                )
                drawRoundRect(
                    color = cut,
                    topLeft = Offset(w * 0.34f, h * 0.12f),
                    size = Size(w * 0.32f, h * 0.70f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                )
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.75f),
                    topLeft = Offset(w * 0.42f, h * 0.085f),
                    size = Size(w * 0.16f, h * 0.028f),
                    cornerRadius = CornerRadius(w * 0.02f, w * 0.02f),
                )
            }

            // The DAC mark, so a saved USB device wears the same trident as its pill.
            OutputKind.USB -> drawUsbTrident(tint)
        }
    }
}
