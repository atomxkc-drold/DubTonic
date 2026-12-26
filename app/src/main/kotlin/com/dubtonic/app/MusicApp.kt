package com.dubtonic.app

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import coil3.SingletonImageLoader
import com.dubtonic.app.data.sync.ArtistPortraitBackfiller
import com.dubtonic.app.data.sync.SyncScheduler
import com.dubtonic.app.feature.player.NotificationChannels
import com.dubtonic.app.playback.audio.AudioDiagnostics
import com.dubtonic.app.ui.image.AppImageLoader
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.inject.Inject

@HiltAndroidApp
class MusicApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var imageLoader: AppImageLoader

    @Inject
    lateinit var portraitBackfiller: ArtistPortraitBackfiller

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    /**
     * Installed before Hilt injects the app, so a broken dependency graph or any
     * later failure still leaves a readable stack in app-private storage.
     */
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        installCrashLogger()
    }

    override fun onCreate() {
        super.onCreate()
        // Channels must exist before the first notification is posted; creating them here
        // also covers a launch that starts a download straight from WorkManager.
        NotificationChannels.ensureCreated(this)
        SingletonImageLoader.setSafe { imageLoader.loader }
        AudioDiagnostics.install(this)
        syncScheduler.schedule()
        portraitBackfiller.start()
    }

    private fun installCrashLogger() {
        CrashReports.install(this)
    }
}

internal object CrashReports {

    private const val FILE_NAME = "crash-latest.txt"
    private const val START_FILE_NAME = "last-start.txt"

    fun install(context: Context) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            write(context, FILE_NAME, describe(error))
            previous?.uncaughtException(thread, error)
        }
        // applicationContext is still null this early in attachBaseContext; the receiver
        // itself is the Application, so write through it.
        val app = context
        kotlin.concurrent.thread(name = "crash-marker", isDaemon = true) {
            write(
                app,
                START_FILE_NAME,
                "started build=${BuildConfig.VERSION_NAME} at=${timestamp()}",
            )
        }
    }

    private fun describe(error: Throwable): String = buildString {
        appendLine("time=${timestamp()}")
        appendLine("version=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
        appendLine("device=${Build.MODEL} sdk=${Build.VERSION.SDK_INT}")
        appendLine()
        appendLine(Log.getStackTraceString(error))
    }

    fun read(context: Context): String? = runCatching {
        val file = File(directory(context), FILE_NAME)
        if (file.exists()) file.readText() else null
    }.getOrNull()

    private fun directory(context: Context): File = context.filesDir

    private fun write(context: Context, name: String, text: String) {
        runCatching {
            val dir = directory(context)
            if (!dir.exists()) dir.mkdirs()
            File(dir, name).writeText(text)
        }
    }

    private fun timestamp(): String =
        LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS"))
}
