package com.dubtonic.app.core.di

import com.dubtonic.app.data.repository.AudioDbArtistProfileRepository
import com.dubtonic.app.data.repository.SubsonicMusicRepository
import com.dubtonic.app.domain.repository.ArtistProfileRepository
import com.dubtonic.app.domain.repository.MusicRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class MusicRepositoryModule {

    @Binds
    @Singleton
    abstract fun bindMusicRepository(
        implementation: SubsonicMusicRepository,
    ): MusicRepository

    @Binds
    @Singleton
    abstract fun bindArtistProfileRepository(
        implementation: AudioDbArtistProfileRepository,
    ): ArtistProfileRepository
}
