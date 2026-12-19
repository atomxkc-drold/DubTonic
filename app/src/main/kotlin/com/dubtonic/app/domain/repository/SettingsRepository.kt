package com.dubtonic.app.domain.repository

import com.dubtonic.app.domain.settings.AppSettings
import kotlinx.coroutines.flow.StateFlow

interface SettingsRepository {
    val settings: StateFlow<AppSettings>

    /** True once the stored settings have been read, so the first frame is not a guess. */
    val ready: StateFlow<Boolean>

    suspend fun update(transform: (AppSettings) -> AppSettings): AppSettings

    suspend fun replace(settings: AppSettings): AppSettings

    suspend fun reset(): AppSettings
}
