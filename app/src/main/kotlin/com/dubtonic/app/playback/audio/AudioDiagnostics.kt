package com.dubtonic.app.playback.audio

import android.content.Context
import android.util.Log
import java.io.File
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Writes the PCM format the audio sink is actually configured with to app-private storage.
 *
 * Pitch-shifted ("chipmunk") playback is almost always a sample-rate or encoding mismatch,
 * and the decisive value is the format arriving at the processor chain versus the device's
 * native output rate. `onConfigure` runs on the playback thread, so the file write is
 * coalesced onto a single background thread and never blocks audio.
 */
object AudioDiagnostics {

    private const val TAG = "DubTonicAudio"
    private const val FILE_NAME = "audio-diagnostics.txt"
    private const val MAX_LINES = 160

    private val lines = ArrayDeque<String>()
    private val flushPending = AtomicBoolean(false)
    private val executor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "audio-diagnostics").apply { isDaemon = true }
    }
    private val clock = DateTimeFormatter.ofPattern("HH:mm:ss.SSS")

    @Volatile
    private var appContext: Context? = null

    fun install(context: Context) {
        appContext = context.applicationContext
    }

    fun record(message: String) {
        Log.i(TAG, message)
        synchronized(lines) {
            lines.addLast("${LocalTime.now().format(clock)} $message")
            while (lines.size > MAX_LINES) lines.removeFirst()
        }
        scheduleFlush()
    }

    private fun scheduleFlush() {
        if (!flushPending.compareAndSet(false, true)) return
        executor.execute {
            flushPending.set(false)
            runCatching { write() }
        }
    }

    private fun write() {
        val context = appContext ?: return
        val text = synchronized(lines) { lines.joinToString("\n") }
        val dir = context.filesDir
        runCatching { File(dir, FILE_NAME).writeText(text) }
    }
}
