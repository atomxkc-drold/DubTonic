package com.dubtonic.app.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Semantic status colours that stay readable on both glass themes. The dark-theme green
 * matches the LOSSLESS badge, so connection health and audio quality speak the same
 * visual language.
 */
fun statusGood(dark: Boolean): Color = if (dark) Color(0xFF3DDC84) else Color(0xFF0B7A3B)

fun statusFair(dark: Boolean): Color = if (dark) Color(0xFFFFA726) else Color(0xFFB85C00)

fun statusBad(dark: Boolean): Color = if (dark) Color(0xFFEF4444) else Color(0xFFC62828)
