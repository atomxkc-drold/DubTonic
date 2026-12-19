package com.dubtonic.app.ui.chrome

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * What the header shows for the library: [title] is text, [imageModel] is a Coil model
 * (a file or a server URL). A null model shows no image at all.
 */
data class LibraryIdentity(
    val title: String,
    val imageModel: Any?,
)

val LocalLibraryIdentity = staticCompositionLocalOf { LibraryIdentity(title = "", imageModel = null) }
