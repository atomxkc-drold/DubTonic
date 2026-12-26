package com.dubtonic.app.core.di

import android.content.Context
import com.dubtonic.app.BuildConfig
import com.dubtonic.app.data.remote.AudioDbApi
import com.dubtonic.app.data.remote.CoverArtArchiveApi
import com.dubtonic.app.data.remote.ItunesApi
import com.dubtonic.app.data.remote.LrclibApi
import com.dubtonic.app.data.remote.PrivacyGateInterceptor
import com.dubtonic.app.data.remote.SubsonicApi
import com.dubtonic.app.data.remote.SubsonicAuthInterceptor
import com.dubtonic.app.data.remote.SubsonicCredentialsStore
import com.dubtonic.app.data.remote.LastFmApi
import com.dubtonic.app.data.remote.MusicBrainzApi
import com.dubtonic.app.data.remote.SubsonicSessionProvider
import com.dubtonic.app.data.remote.WikipediaApi
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Response
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    @Provides
    @Singleton
    fun provideHttpCache(@ApplicationContext context: Context): Cache =
        Cache(File(context.cacheDir, "subsonic_http"), 64L * 1024L * 1024L)

    /**
     * One keep-alive pool for API, artwork and TheAudioDB clients. All three talk to the same
     * server most of the time, so sharing the pool lets artwork reuse the TCP/TLS connection
     * the JSON call just opened instead of handshaking again for every cover.
     */
    @Provides
    @Singleton
    fun provideConnectionPool(): ConnectionPool =
        ConnectionPool(maxIdleConnections = 8, keepAliveDuration = 5, timeUnit = TimeUnit.MINUTES)

    @Provides
    @Singleton
    fun provideOkHttpClient(
        authInterceptor: SubsonicAuthInterceptor,
        privacyGate: PrivacyGateInterceptor,
        cache: Cache,
        pool: ConnectionPool,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(privacyGate)
        .addInterceptor(authInterceptor)
        .connectionPool(pool)
        .cache(cache)
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        // No callTimeout: it would abort large track downloads mid-stream. Read timeout governs stalls.
        .retryOnConnectionFailure(true)
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl("https://localhost/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideSubsonicApi(retrofit: Retrofit): SubsonicApi =
        retrofit.create(SubsonicApi::class.java)

    /**
     * Client used by Coil for cover art. It marks requests as image responses (so the auth
     * interceptor skips the JSON format parameter) and authenticates them at request time,
     * which keeps artwork URLs credential-free and therefore cacheable and storable.
     */
    @Provides
    @Singleton
    @Named(IMAGE_CLIENT)
    fun provideImageOkHttpClient(
        authInterceptor: SubsonicAuthInterceptor,
        privacyGate: PrivacyGateInterceptor,
        pool: ConnectionPool,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(privacyGate)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header("Accept", "image/*")
                    .build()
            )
        }
        .addInterceptor(authInterceptor)
        .connectionPool(pool)
        // Coil owns the artwork disk cache; keeping a second OkHttp cache here wrote every
        // cover to disk twice and doubled cache maintenance. Stream the bytes straight through.
        .cache(null)
        // A fast fling can queue dozens of covers; cap them so artwork never starves the
        // metadata calls that are building the screen.
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 12
                maxRequestsPerHost = 6
            }
        )
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    const val IMAGE_CLIENT = "subsonic_images"

    /**
     * Client for TheAudioDB. It carries the privacy gate and nothing else: the Subsonic auth
     * interceptor must never run here, or the salted server token would be sent to a third
     * party. Images come from r2.theaudiodb.com unauthenticated, so Coil uses its own client.
     */
    @Provides
    @Singleton
    @Named(AUDIODB_CLIENT)
    fun provideAudioDbClient(
        privacyGate: PrivacyGateInterceptor,
        pool: ConnectionPool,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(privacyGate)
        .connectionPool(pool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    @Provides
    @Singleton
    fun provideAudioDbApi(
        @Named(AUDIODB_CLIENT) client: OkHttpClient,
        json: Json,
    ): AudioDbApi = Retrofit.Builder()
        .baseUrl("https://www.theaudiodb.com/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(AudioDbApi::class.java)

    const val AUDIODB_CLIENT = "audiodb"

    /**
     * YouTube Data API. Same rules as TheAudioDB: the privacy gate runs, the Subsonic auth
     * interceptor never does, so the salted server token cannot leak to Google.
     */
    @Provides
    @Singleton
    @Named(YOUTUBE_CLIENT)
    fun provideYoutubeClient(
        privacyGate: PrivacyGateInterceptor,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(privacyGate)
        // Dedicated pool so cover art / Subsonic traffic never evicts the hot HTTP/2
        // connection to music.youtube.com, and several home/explore/library/player calls can
        // multiplex at once.
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .dispatcher(
            Dispatcher().apply {
                maxRequests = 24
                maxRequestsPerHost = 12
            },
        )
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .pingInterval(30, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    const val YOUTUBE_CLIENT = "youtube_data"

    /**
     * MusicBrainz asks for an identifiable client with a contact URL and caps traffic at one
     * request a second. Its search endpoint also sits behind a global rate limiter that answers
     * `503` with `Retry-After: 1` whenever the shared pool is busy, so every keyless metadata
     * host gets a bounded retry that honours that header instead of treating it as offline.
     * Wikipedia, iTunes, Last.fm, LRCLIB and TheAudioDB ride along on the same pool; the privacy
     * gate still applies to all of them.
     */
    @Provides
    @Singleton
    @Named(METADATA_CLIENT)
    fun provideMetadataClient(
        privacyGate: PrivacyGateInterceptor,
        pool: ConnectionPool,
    ): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(privacyGate)
        .addInterceptor { chain ->
            chain.proceed(
                chain.request().newBuilder()
                    .header(
                        "User-Agent",
                        "DubTonic/${BuildConfig.VERSION_NAME} " +
                            "( https://github.com/atomxkc-drold/DubTonic )",
                    )
                    .build(),
            )
        }
        .addInterceptor(RetryAfterInterceptor(RETRY_AFTER_HOSTS))
        .connectionPool(pool)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /** Keyless metadata hosts that rate-limit with 503/429 plus a Retry-After header. */
    private val RETRY_AFTER_HOSTS = setOf(
        "musicbrainz.org",
        "coverartarchive.org",
        "lrclib.net",
    )

    /**
     * Re-sends a throttled GET a few times, waiting what the server asks (clamped to 1..10 s),
     * so a transient global rate-limit reply does not read as "service unavailable".
     */
    private class RetryAfterInterceptor(
        private val hosts: Set<String>,
        private val maxAttempts: Int = 5,
    ) : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val request = chain.request()
            if (request.method != "GET" || request.url.host !in hosts) {
                return chain.proceed(request)
            }
            var attempt = 0
            while (true) {
                val response = chain.proceed(request)
                attempt++
                if ((response.code != 503 && response.code != 429) || attempt >= maxAttempts) {
                    return response
                }
                val waitSeconds = response.header("Retry-After")?.trim()?.toLongOrNull()
                    ?.coerceIn(1L, 10L)
                    ?: 1L
                response.close()
                try {
                    Thread.sleep(waitSeconds * 1_000L + 150L)
                } catch (interrupted: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw IOException("Interrupted while waiting to retry ${request.url}", interrupted)
                }
            }
        }
    }

    @Provides
    @Singleton
    fun provideMusicBrainzApi(
        @Named(METADATA_CLIENT) client: OkHttpClient,
        json: Json,
    ): MusicBrainzApi = Retrofit.Builder()
        .baseUrl("https://musicbrainz.org/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(MusicBrainzApi::class.java)

    @Provides
    @Singleton
    fun provideWikipediaApi(
        @Named(METADATA_CLIENT) client: OkHttpClient,
        json: Json,
    ): WikipediaApi = Retrofit.Builder()
        .baseUrl("https://en.wikipedia.org/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(WikipediaApi::class.java)

    @Provides
    @Singleton
    fun provideLastFmApi(
        @Named(METADATA_CLIENT) client: OkHttpClient,
        json: Json,
    ): LastFmApi = Retrofit.Builder()
        .baseUrl("https://ws.audioscrobbler.com/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(LastFmApi::class.java)

    @Provides
    @Singleton
    fun provideCoverArtArchiveApi(
        @Named(METADATA_CLIENT) client: OkHttpClient,
        json: Json,
    ): CoverArtArchiveApi = Retrofit.Builder()
        .baseUrl("https://coverartarchive.org/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(CoverArtArchiveApi::class.java)

    @Provides
    @Singleton
    fun provideItunesApi(
        @Named(METADATA_CLIENT) client: OkHttpClient,
        json: Json,
    ): ItunesApi = Retrofit.Builder()
        .baseUrl("https://itunes.apple.com/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(ItunesApi::class.java)

    @Provides
    @Singleton
    fun provideLrclibApi(
        @Named(METADATA_CLIENT) client: OkHttpClient,
        json: Json,
    ): LrclibApi = Retrofit.Builder()
        .baseUrl("https://lrclib.net/")
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(LrclibApi::class.java)

    const val METADATA_CLIENT = "metadata"
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RemoteBindingsModule {

    @Binds
    @Singleton
    abstract fun bindSessionProvider(
        store: SubsonicCredentialsStore,
    ): SubsonicSessionProvider
}
