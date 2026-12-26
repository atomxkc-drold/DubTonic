package com.dubtonic.app.ui.image

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.crossfade
import coil3.request.allowHardware
import coil3.toBitmap
import com.dubtonic.app.core.di.NetworkModule
import com.dubtonic.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

/**
 * Single Coil loader for the app.
 *
 * Cover art is fetched through the authenticated OkHttp client, so request URLs carry no
 * credentials: memory and disk cache keys stay stable when the server rotates the token,
 * and nothing secret can leak into a persisted URI.
 */
@Singleton
class AppImageLoader @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
    @Named(NetworkModule.IMAGE_CLIENT) private val imageClient: OkHttpClient,
) {
    /**
     * Built on first use rather than in the constructor, so the settings flow has had a
     * chance to publish the user's cache sizes. Constructed eagerly at app start it always
     * saw the defaults.
     */
    val loader: ImageLoader by lazy {
        val cacheSettings = settings.settings.value.cache
        ImageLoader.Builder(context)
        .components {
            add(
                OkHttpNetworkFetcherFactory(
                    callFactory = { imageClient },
                ),
            )
        }
        .memoryCache {
            MemoryCache.Builder()
                .maxSizePercent(context, cacheSettings.imageMemoryPercent / 100.0)
                .build()
        }
        .diskCache {
            DiskCache.Builder()
                .directory(File(context.cacheDir, "image_cache").toOkioPath())
                .maxSizeBytes(cacheSettings.imageDiskMb.toLong() * 1024L * 1024L)
                .build()
        }
            // Subsonic servers usually send no cache directives for artwork, so Coil keeps it.
            .crossfade(220)
            .build()
    }

    /**
     * Bitmap for the media notification, through the same authenticated client.
     *
     * Hardware bitmaps cannot be drawn onto a software [android.graphics.Canvas], which the
     * backdrop renderer does, so these are always software copies.
     */
    suspend fun bitmapFor(uri: Uri, size: Int = 512): Bitmap? =
        (loader.execute(
            ImageRequest.Builder(context)
                .data(uri)
                .size(size)
                .allowHardware(false)
                .build()
        ) as? SuccessResult)
            ?.image
            ?.toBitmap()

    private val recentPreloads = ArrayDeque<String>()
    private val preloadLock = Any()

    fun preload(uri: Uri?, size: Int = 512) {
        if (uri == null) return
        val key = "$size|$uri"
        synchronized(preloadLock) {
            if (key in recentPreloads) return
            recentPreloads.addLast(key)
            if (recentPreloads.size > MAX_RECENT_PRELOADS) recentPreloads.removeFirst()
        }
        loader.enqueue(
            ImageRequest.Builder(context)
                .data(uri)
                .size(size)
                .build()
        )
    }

    private companion object {
        const val MAX_RECENT_PRELOADS = 64
    }
}
