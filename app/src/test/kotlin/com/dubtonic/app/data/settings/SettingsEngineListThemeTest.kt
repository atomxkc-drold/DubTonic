package com.dubtonic.app.data.settings

import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.domain.settings.BuiltInTheme
import com.dubtonic.app.domain.settings.ListLayoutSettings
import com.dubtonic.app.domain.settings.UiSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsEngineListThemeTest {

    @Test
    fun `retired built-in themes fall back without discarding other settings`() {
        val retired = listOf(
            "EMBER_CLAY",
            "SAKURA_PAPER",
            "NIGHT_BLOOM",
            "KILN_SMOKE",
            "DEEP_SIGNAL",
            "GRAPHITE_MINT",
            "GLASS",
            "OLD_MATERIAL_YOU",
            "GLASS_LIGHT",
            "OLD_MATERIAL_YOU_DARK",
            "OLD_ANDROID_LIGHT",
            "AQUA",
            "NEUMORPHIC_PEARL",
            "VAPORWAVE",
            "FLUENT_MICA",
            "DRACULA",
            "NORD",
        )
        retired.forEach { name ->
            val decoded = SettingsEngine.decode(
                """{"schemaVersion":7,"ui":{"builtInTheme":"$name","reducedMotion":true}}""",
            )
            assertEquals(name, BuiltInTheme.MATTE_FROST, decoded.ui.builtInTheme)
            assertEquals(name, true, decoded.ui.reducedMotion)
        }
    }

    @Test
    fun `defaults to Matte Frost and pills everywhere`() {
        val decoded = SettingsEngine.decode("""{"schemaVersion":6,"ui":{}}""")
        assertEquals(BuiltInTheme.MATTE_FROST, decoded.ui.builtInTheme)
        AppListCategory.All.forEach { category ->
            assertEquals(AppListLayout.PILLS, decoded.ui.listLayouts.layoutFor(category))
            assertEquals(2, decoded.ui.listLayouts.gridColumnsFor(category))
        }
    }

    @Test
    fun `built-in theme and list layouts persist through encode and decode`() {
        val settings = AppSettings(
            ui = UiSettings(
                builtInTheme = BuiltInTheme.PAPER_TIGER_DARK,
                listLayouts = ListLayoutSettings(
                    layouts = mapOf(
                        "songs" to "detailed_cards",
                        "artists" to "grid",
                        "albums" to "cards",
                        "playlists" to "compact_list",
                        "local" to "detailed_list",
                        "mixes" to "grid",
                    ),
                    gridColumns = mapOf("artists" to 4, "mixes" to 3),
                ),
            ),
        )
        val roundTripped = SettingsEngine.decode(SettingsEngine.encode(settings))
        assertEquals(BuiltInTheme.PAPER_TIGER_DARK, roundTripped.ui.builtInTheme)
        val gruvbox = settings.copy(ui = settings.ui.copy(builtInTheme = BuiltInTheme.GRUVBOX))
        assertEquals(
            BuiltInTheme.GRUVBOX,
            SettingsEngine.decode(SettingsEngine.encode(gruvbox)).ui.builtInTheme,
        )
        assertEquals(
            AppListLayout.DETAILED_CARDS,
            roundTripped.ui.listLayouts.layoutFor(AppListCategory.SONGS),
        )
        assertEquals(
            AppListLayout.COMPACT_LIST,
            roundTripped.ui.listLayouts.layoutFor(AppListCategory.PLAYLISTS),
        )
        assertEquals(4, roundTripped.ui.listLayouts.gridColumnsFor(AppListCategory.ARTISTS))
        assertEquals(3, roundTripped.ui.listLayouts.gridColumnsFor(AppListCategory.MIXES))
        assertEquals(2, roundTripped.ui.listLayouts.gridColumnsFor(AppListCategory.SONGS))
    }

    @Test
    fun `normalize drops unknown categories and clamps grid columns`() {
        val normalized = SettingsEngine.normalize(
            AppSettings(
                ui = UiSettings(
                    listLayouts = ListLayoutSettings(
                        layouts = mapOf(
                            "songs" to "compact_list",
                            "bogus" to "cards",
                            "albums" to "diagonal",
                            "local" to " GRID ",
                        ),
                        gridColumns = mapOf(
                            "songs" to 1,
                            "artists" to 9,
                            "bogus" to 3,
                            "mixes" to 3,
                        ),
                    ),
                ),
            ),
        ).ui.listLayouts
        assertEquals(
            mapOf("songs" to "compact_list", "local" to "grid"),
            normalized.layouts,
        )
        assertEquals(mapOf("songs" to 2, "artists" to 4, "mixes" to 3), normalized.gridColumns)
        assertEquals(AppListLayout.PILLS, normalized.layoutFor(AppListCategory.ALBUMS))
        assertEquals(AppListLayout.PILLS, normalized.layoutFor(AppListCategory.PLAYLISTS))
    }
}
