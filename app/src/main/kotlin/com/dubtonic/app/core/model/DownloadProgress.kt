package com.dubtonic.app.core.model

import kotlin.math.roundToInt

/** What the download pipeline is doing right now. */
enum class DownloadPhase {
    DOWNLOADING,
    CONVERTING,
}

/**
 * Live state of the download currently writing to disk.
 *
 * [totalBytes] is 0 when the server sends no Content-Length, which is why the UI and the
 * notification both fall back to an indeterminate indicator instead of guessing a percent.
 */
data class DownloadProgress(
    val trackId: String,
    val title: String,
    val bytesDownloaded: Long = 0,
    val totalBytes: Long = 0,
    val active: Boolean = true,
    val phase: DownloadPhase = DownloadPhase.DOWNLOADING,
) {
    val isDeterminate: Boolean
        get() = phase == DownloadPhase.DOWNLOADING && totalBytes > 0

    val fraction: Float
        get() = if (isDeterminate) {
            (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    val percent: Int get() = (fraction * 100f).roundToInt()

    /** "42%", bytes received when the length is unknown, or the conversion stage. */
    val label: String
        get() = when {
            phase == DownloadPhase.CONVERTING -> "Converting…"
            isDeterminate -> "$percent%"
            else -> formatBytes(bytesDownloaded)
        }
}

internal fun formatBytes(bytes: Long): String = when {
    bytes < 1_024 -> "$bytes B"
    bytes < 1_048_576 -> "${bytes / 1_024} KB"
    else -> "%.1f MB".format(bytes / 1_048_576.0)
}
