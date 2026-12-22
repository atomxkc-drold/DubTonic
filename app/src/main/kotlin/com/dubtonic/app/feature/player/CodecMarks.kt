package com.dubtonic.app.feature.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.ui.icons.PlayerIcons

/**
 * The little Bluetooth tile used inline with the link details: the familiar blue oval with
 * the white rune, small enough to sit in a single text line.
 */
@Composable
fun BluetoothMark(size: Dp = 15.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(width = size * 0.86f, height = size)
            .clip(RoundedCornerShape(percent = 46))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF2E8BE6), Color(0xFF0F4CA3)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = PlayerIcons.Bluetooth,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(size * 0.62f),
        )
    }
}

/**
 * The LDAC wordmark in its yellow, set tight so it reads as a logo at 12-14dp tall instead
 * of as another word in the technical line.
 */
@Composable
fun LdacMark(height: Dp = 14.dp, modifier: Modifier = Modifier) {
    val dark = com.dubtonic.app.ui.chrome.LocalChrome.current.dark
    // The yellow wordmark disappears on the light canvas without a dark plate behind it.
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(Color.Black.copy(alpha = if (dark) 0.28f else 0.34f))
            .padding(horizontal = height * 0.34f, vertical = height * 0.05f),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "LDAC",
            color = Color(0xFFFFD21A),
            style = TextStyle(
                fontSize = (height.value * 0.74f).sp,
                fontWeight = FontWeight.Black,
                fontStyle = FontStyle.Italic,
                letterSpacing = 0.1.sp,
            ),
            maxLines = 1,
        )
    }
}

/** The AAC mark: the nested signal arcs followed by the letters, sized for a text line. */
@Composable
fun AacMark(
    height: Dp = 14.dp,
    tint: Color = Color.White.copy(alpha = 0.6f),
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(height * 0.22f),
    ) {
        Canvas(Modifier.size(width = height * 0.9f, height = height)) {
            val stroke = size.minDimension * 0.10f
            repeat(3) { index ->
                val inset = size.minDimension * (0.08f + index * 0.16f)
                drawArc(
                    color = tint,
                    startAngle = 110f,
                    sweepAngle = 140f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(size.width - inset * 2, size.height - inset * 2),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
        }
        Text(
            text = "AAC",
            color = tint,
            style = TextStyle(
                fontSize = (height.value * 0.62f).sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.1.sp,
            ),
            maxLines = 1,
        )
    }
}

/** The SBC mark: the letters in a thin box, exactly how the codec brands itself. */
@Composable
fun SbcMark(
    height: Dp = 13.dp,
    tint: Color = Color.White.copy(alpha = 0.6f),
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .border(1.dp, tint, RoundedCornerShape(2.dp))
            .padding(horizontal = 3.dp, vertical = 0.dp),
    ) {
        Text(
            text = "SBC",
            color = tint,
            style = TextStyle(
                fontSize = (height.value * 0.58f).sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 0.2.sp,
            ),
            maxLines = 1,
        )
    }
}

/** Picks the right codec logo, falling back to plain mono text for anything unknown. */
@Composable
fun CodecMark(
    codec: String?,
    tint: Color = Color.White.copy(alpha = 0.6f),
    height: Dp = 14.dp,
) {
    when (codec?.trim()?.uppercase()) {
        "LDAC" -> LdacMark(height = height)
        "AAC", "M4A" -> AacMark(height = height, tint = tint)
        "SBC" -> SbcMark(height = height, tint = tint)
        else -> Text(
            text = codec.orEmpty(),
            color = tint,
            style = TextStyle(
                fontSize = (height.value * 0.62f).sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
        )
    }
}
