package com.dubtonic.app.feature.home

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import com.dubtonic.app.ui.chrome.LocalPillTransparency

/**
 * The mini player's material at pill scale: the artwork named by [uri] blown up, blurred,
 * scrimmed and washed with the pill's own tint. All pills request one 256 px decode, so a
 * screen full of them shares a single bitmap.
 */
@Composable
fun BoxScope.PillArtBackdrop(
    uri: Uri?,
    tint: Color,
    tintAlpha: Float = 0.20f,
    blurDp: Int = 16,
    scrimAlpha: Float = 0.34f,
) {
    if (uri == null) return
    val context = LocalContext.current
    val transparency = LocalPillTransparency.current
    val surfaceAlpha = (1f - transparency).coerceIn(0.05f, 1f)
    val request = remember(uri, context) {
        ImageRequest.Builder(context)
            .data(uri)
            .size(256)
            .allowHardware(false)
            .build()
    }
    AsyncImage(
        model = request,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                alpha = surfaceAlpha
                scaleX = 1.2f
                scaleY = 1.2f
            }
            .blur(blurDp.dp),
    )
    Box(
        Modifier
            .matchParentSize()
            .background(Color.Black.copy(alpha = scrimAlpha * surfaceAlpha)),
    )
    if (tintAlpha > 0f) {
        Box(
            Modifier
                .matchParentSize()
                .background(tint.copy(alpha = tintAlpha * surfaceAlpha)),
        )
    }
}
