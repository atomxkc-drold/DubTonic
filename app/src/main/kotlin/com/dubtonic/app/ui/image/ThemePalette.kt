package com.dubtonic.app.ui.image

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.dubtonic.app.domain.settings.StoredPalette

/** Snapshot of the palette on screen, stored with a theme preset. */
fun AlbumColors.toStoredPalette(): StoredPalette = StoredPalette(
    primary = primary.toArgb().toLong(),
    secondary = secondary.toArgb().toLong(),
    background = background.toArgb().toLong(),
    onPrimary = onPrimary.toArgb().toLong(),
    accents = accents.take(8).map { it.toArgb().toLong() },
)

/** Rebuilds the palette a preset pinned, so the whole UI can keep those colours. */
fun StoredPalette.toAlbumColors(): AlbumColors = AlbumColors(
    primary = Color(primary.toInt()),
    secondary = Color(secondary.toInt()),
    background = Color(background.toInt()),
    onPrimary = Color(onPrimary.toInt()),
    accents = accents.map { Color(it.toInt()) },
)
