package com.dubtonic.app.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import coil3.compose.AsyncImage
import com.dubtonic.app.domain.stream.CustomStreamKind
import com.dubtonic.app.domain.stream.CustomStreamLink
import java.io.File

/** Renders a custom stream link's chosen image, installed app icon, or a letter fallback. */
@Composable
fun StreamLinkIcon(
    link: CustomStreamLink,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
    fallbackInk: Color = Color.White,
    fallbackBackground: Color = Color.White.copy(alpha = 0.10f),
) {
    val context = LocalContext.current
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(fallbackBackground),
        contentAlignment = Alignment.Center,
    ) {
        val iconPath = link.iconPath
        if (link.kind == CustomStreamKind.WEB && !iconPath.isNullOrBlank() && File(iconPath).isFile) {
            AsyncImage(
                model = File(iconPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().clip(CircleShape),
            )
        } else if (link.kind == CustomStreamKind.APP) {
            val bitmap = remember(link.target) {
                runCatching {
                    context.packageManager.getApplicationIcon(link.target)
                        .toBitmap(128, 128)
                        .asImageBitmap()
                }.getOrNull()
            }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize().clip(CircleShape),
                )
            } else {
                FallbackLetter(link.label, fallbackInk)
            }
        } else {
            FallbackLetter(link.label, fallbackInk)
        }
    }
}

@Composable
private fun FallbackLetter(label: String, ink: Color) {
    Text(
        text = label.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "?",
        color = ink,
        fontSize = 16.sp,
        fontWeight = FontWeight.Bold,
    )
}
