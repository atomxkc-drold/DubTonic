package com.dubtonic.app.data.settings

import com.dubtonic.app.domain.settings.AppSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class SettingsEngineHiddenTracksTest {

    @Test
    fun hiddenTrackKeysSurviveRoundTripAndDropBlankEntries() {
        val settings = AppSettings().copy(
            library = AppSettings().library.copy(
                hiddenTrackKeys = setOf("song\u0000artist\u0000album\u0000180", "  ", ""),
            ),
        )
        val decoded = SettingsEngine.decode(SettingsEngine.encode(settings))
        assertEquals(setOf("song\u0000artist\u0000album\u0000180"), decoded.library.hiddenTrackKeys)
    }
}
