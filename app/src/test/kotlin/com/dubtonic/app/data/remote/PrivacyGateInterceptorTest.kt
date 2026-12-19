package com.dubtonic.app.data.remote

import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.domain.settings.UiSettings
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrivacyGateInterceptorTest {

    @Test
    fun allowsTrafficWhenSwitchIsOff() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("ok"))
            val client = OkHttpClient.Builder()
                .addInterceptor(PrivacyGateInterceptor(FakeSettings(kill = false)))
                .build()
            val response = client.newCall(
                Request.Builder().url(server.url("/ping")).build(),
            ).execute()
            assertEquals(200, response.code)
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun blocksTrafficWhenSwitchIsOn() {
        MockWebServer().use { server ->
            server.enqueue(MockResponse().setBody("ok"))
            val client = OkHttpClient.Builder()
                .addInterceptor(PrivacyGateInterceptor(FakeSettings(kill = true)))
                .build()
            try {
                client.newCall(Request.Builder().url(server.url("/ping")).build()).execute()
                error("expected privacy block")
            } catch (error: IOException) {
                assertTrue(error.message.orEmpty().contains("Privacy mode"))
            }
            assertEquals(0, server.requestCount)
        }
    }

    private class FakeSettings(kill: Boolean) : SettingsRepository {
        override val settings: StateFlow<AppSettings> = MutableStateFlow(
            AppSettings(ui = UiSettings(privacyKillSwitch = kill)),
        )

        override val ready: StateFlow<Boolean> = MutableStateFlow(true)

        override suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings =
            settings.value

        override suspend fun replace(settings: AppSettings): AppSettings = settings

        override suspend fun reset(): AppSettings = AppSettings()
    }
}
