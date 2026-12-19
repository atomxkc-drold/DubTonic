package com.dubtonic.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * Gold reserved for favourited marks. Matches the ring the Now Playing cover draws, so a
 * favourited song reads the same wherever it appears.
 */
val FavoriteGold: Color = Color(0xFFF2C14E)

/** Silver for a four-star rating: great, but not the perfect five. */
val RatingSilver: Color = Color(0xFFC3CBD1)

/**
 * The colour a rated track's stars take. A perfect 5 is gold (the same gold as the favourite
 * ring), 4 and 4.5 are silver, and anything below stays neutral: the caller's own ink, which
 * is near-white on the dark surface and near-black on the light one.
 */
fun ratingColor(rating: Float, ink: Color): Color = when {
    rating >= 5f -> FavoriteGold
    rating >= 4f -> RatingSilver
    else -> ink
}

/** 5 as "5", 4.5 as "4.5", unrated as "0". */
fun ratingLabel(rating: Float): String =
    if (rating % 1f == 0f) rating.toInt().toString() else "%.1f".format(rating)

private val DarkScheme = darkColorScheme(
    primary = Color(0xFF9FD8CB),
    secondary = Color(0xFFB8C4D9),
    background = Color(0xFF0B0F0E),
    surface = Color(0xFF121817),
)

private val LightScheme = lightColorScheme(
    primary = Color(0xFF2F6F63),
    secondary = Color(0xFF4A5A70),
    background = Color(0xFFF4F7F5),
    surface = Color(0xFFFFFFFF),
)

@Composable
fun DubTonicTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        darkTheme -> DarkScheme
        else -> LightScheme
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
