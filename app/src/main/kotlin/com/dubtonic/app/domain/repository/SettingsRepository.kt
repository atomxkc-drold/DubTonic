package com.dubtonic.app.domain.repository

import com.dubtonic.app.data.settings.AppSettings
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val settings: StateFlow<AppSettings>

    suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings

    suspend fun replace(settings: AppSettings): AppSettings

    suspend fun reset(): AppSettings
}
