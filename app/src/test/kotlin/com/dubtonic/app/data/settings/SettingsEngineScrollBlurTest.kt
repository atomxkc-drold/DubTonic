package com.dubtonic.app.data.settings

import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.domain.settings.ScrollBlurMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SettingsEngineScrollBlurTest {

    @Test
    fun legacyMotionBlurOnBecomesMotionMode() {
        val settings = SettingsEngine.decode(
            """{"schemaVersion":5,"ui":{"scrollMotionBlur":true}}""",
        )
        assertEquals(ScrollBlurMode.MOTION, settings.ui.scrollBlurMode)
        assertEquals(AppSettings.CURRENT_SCHEMA_VERSION, settings.schemaVersion)
    }

    @Test
    fun legacyMotionBlurOffBecomesOffMode() {
        val settings = SettingsEngine.decode(
            """{"schemaVersion":5,"ui":{"scrollMotionBlur":false}}""",
        )
        assertEquals(ScrollBlurMode.OFF, settings.ui.scrollBlurMode)
    }

    @Test
    fun stickyModeSurvivesARoundTrip() {
        val sticky = AppSettings().copy(
            ui = AppSettings().ui.copy(scrollBlurMode = ScrollBlurMode.STICKY),
        )
        val decoded = SettingsEngine.decode(SettingsEngine.encode(sticky))
        assertEquals(ScrollBlurMode.STICKY, decoded.ui.scrollBlurMode)
        // The legacy switch is kept in step for older installs, never left true.
        assertFalse(decoded.ui.scrollMotionBlur)
    }
}
