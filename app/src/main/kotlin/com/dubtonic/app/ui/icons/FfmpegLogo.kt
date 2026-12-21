package com.dubtonic.app.ui.icons

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The green used by the FFmpeg mark on light surfaces and as the dark-mode tile. */
val FfmpegGreen: Color = Color(0xFF0E7A1E)

/**
 * The official FFmpeg zigzag mark, traced from the project's SVG logo. It is filled white
 * and tinted by [Icon], so the same vector works on a green tile and on a white one.
 */
val FfmpegMark: ImageVector = ImageVector.Builder(
    name = "FfmpegMark",
    defaultWidth = 62.dp,
    defaultHeight = 60.dp,
    viewportWidth = 62f,
    viewportHeight = 60f,
).apply {
    addPath(
        pathData = PathParser().parsePathString(FFMPEG_MARK_PATH).toNodes(),
        fill = SolidColor(Color.White),
    )
}.build()

@Composable
fun FfmpegMarkIcon(
    modifier: Modifier = Modifier,
    tint: Color = Color.White,
    contentDescription: String? = "FFmpeg",
) {
    Icon(
        imageVector = FfmpegMark,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier,
    )
}

/**
 * The app-icon treatment from the FFmpeg brand: a green rounded tile with a white mark in
 * dark mode, and a white tile with the green mark in light mode.
 */
@Composable
fun FfmpegTile(
    size: Dp = 32.dp,
    dark: Boolean,
) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.24f))
            .background(if (dark) FfmpegGreen else Color.White),
        contentAlignment = Alignment.Center,
    ) {
        FfmpegMarkIcon(
            tint = if (dark) Color.White else FfmpegGreen,
            contentDescription = null,
            modifier = Modifier.size(size * 0.64f),
        )
    }
}

private const val FFMPEG_MARK_PATH =
    "m23.808 3.106-12.804 14.933v6.319l19.018-21.778 30.485-2.58-44.687 47.006 " +
        "5.894.34 32.454-33.446v31.748l-3.63 3.411 9.221.545v8.799l-28.786-2.438 " +
        "14.624-14.228v-7.06l-20.876 20.76-24.721-2.093 39.798-43.302-6.603.39" +
        "-28.74 31.885v-27.091l2.704-3.255-6.648.393v-7.286z"
