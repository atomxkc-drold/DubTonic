package com.dubtonic.app.core.di

import com.dubtonic.app.data.settings.DataStoreSettingsRepository
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.playback.StreamPlaybackFallback
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SettingsModule {

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(
        implementation: DataStoreSettingsRepository,
    ): SettingsRepository

    @Module
    @InstallIn(SingletonComponent::class)
    object StreamPlaybackFallbackProvider {
        @Provides
        @Singleton
        fun provideStreamPlaybackFallback(): StreamPlaybackFallback = StreamPlaybackFallback()
    }
}
