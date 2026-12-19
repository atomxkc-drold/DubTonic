package com.dubtonic.app.data.settings

import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.domain.settings.UiSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsEngineCollapseTest {

    @Test
    fun `collapsed sections keep only known ids once`() {
        val normalized = SettingsEngine.normalize(
            AppSettings(
                ui = UiSettings(
                    collapsedSettingsSections = listOf(
                        "server",
                        "bogus",
                        "server",
                        "network",
                    ),
                ),
            ),
        )
        assertEquals(listOf("server", "network"), normalized.ui.collapsedSettingsSections)
    }

    @Test
    fun `missing collapse list means every section is open`() {
        val decoded = SettingsEngine.decode("""{"schemaVersion":6,"ui":{}}""")
        assertEquals(emptyList<String>(), decoded.ui.collapsedSettingsSections)
    }
}
