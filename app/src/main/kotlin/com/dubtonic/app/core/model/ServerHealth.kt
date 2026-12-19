package com.dubtonic.app.core.model

/** Coarse colour bands for the server round-trip shown in Settings and Now Playing. */
enum class ServerHealthGrade {
    UNKNOWN,
    GOOD,
    FAIR,
    POOR,
    OFFLINE,

    /** Polling is intentionally off (privacy kill-switch or no server). */
    DISABLED,
}

/**
 * Last measured Subsonic `ping` round-trip. [millis] is null for offline/disabled states;
 * [checkedAtMillis] is elapsed wall time so the UI can show a stale value honestly.
 */
data class ServerHealth(
    val millis: Int? = null,
    val grade: ServerHealthGrade = ServerHealthGrade.UNKNOWN,
    val checkedAtMillis: Long = 0L,
) {
    companion object {
        /** Good under 150 ms, fair under 400 ms; anything slower is visible as poor. */
        fun gradeFor(millis: Int): ServerHealthGrade = when {
            millis <= 150 -> ServerHealthGrade.GOOD
            millis <= 400 -> ServerHealthGrade.FAIR
            else -> ServerHealthGrade.POOR
        }
    }
}
