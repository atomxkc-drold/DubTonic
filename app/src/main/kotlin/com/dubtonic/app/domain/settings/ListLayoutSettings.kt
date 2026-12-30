package com.dubtonic.app.domain.settings

import kotlinx.serialization.Serializable

/**
 * The list families the Lists setting can lay out. Every list surface in the app except
 * the Home shelves picks its layout from the matching category here.
 */
enum class AppListCategory(val key: String, val label: String) {
    SONGS("songs", "Songs"),
    ARTISTS("artists", "Artists"),
    ALBUMS("albums", "Albums"),
    PLAYLISTS("playlists", "Playlists"),
    LOCAL("local", "Local & downloads"),
    MIXES("mixes", "Mixes");

    companion object {
        val All: List<AppListCategory> = entries

        fun fromKey(key: String): AppListCategory? = entries.firstOrNull { it.key == key }
    }
}

/** One layout choice for a list category. Pills is the default look for every list. */
enum class AppListLayout(val key: String, val label: String) {
    PILLS("pills", "Pills"),
    DETAILED_LIST("detailed_list", "Detailed list"),
    COMPACT_LIST("compact_list", "Compact list"),
    CARDS("cards", "Cards"),
    DETAILED_CARDS("detailed_cards", "Detailed cards"),
    GRID("grid", "Grid");

    companion object {
        val All: List<AppListLayout> = entries

        fun fromKey(key: String): AppListLayout? = entries.firstOrNull { it.key == key }
    }
}

/**
 * Persisted per-category list layouts and grid column counts. Unknown keys and values are
 * dropped by SettingsEngine, so a hand-edited file can never corrupt a list screen.
 */
@Serializable
data class ListLayoutSettings(
    val layouts: Map<String, String> = emptyMap(),
    /** Square grid edge per category: 2 (2×2), 3 (3×3) or 4 (4×4). */
    val gridColumns: Map<String, Int> = emptyMap(),
) {
    fun layoutFor(category: AppListCategory): AppListLayout =
        AppListLayout.fromKey(layouts[category.key] ?: "") ?: AppListLayout.PILLS

    fun gridColumnsFor(category: AppListCategory): Int =
        (gridColumns[category.key] ?: DEFAULT_GRID_COLUMNS).coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)

    fun withLayout(category: AppListCategory, layout: AppListLayout): ListLayoutSettings =
        copy(layouts = layouts + (category.key to layout.key))

    fun withGridColumns(category: AppListCategory, columns: Int): ListLayoutSettings =
        copy(
            gridColumns = gridColumns + (
                category.key to columns.coerceIn(MIN_GRID_COLUMNS, MAX_GRID_COLUMNS)
                ),
        )

    companion object {
        const val MIN_GRID_COLUMNS: Int = 2
        const val MAX_GRID_COLUMNS: Int = 4
        const val DEFAULT_GRID_COLUMNS: Int = 2
    }
}
