package com.dubtonic.app.feature.smart

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The on-device text-embedding model that powers Smart Library.
 *
 * The 6 MB MediaPipe Universal Sentence Encoder is downloaded only when the user asks for
 * the feature, stored in app-private storage, and can be deleted again from the same screen.
 * Nothing about the library or the queries leaves the phone.
 */
@Singleton
class SmartModelStore @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    private val dir: File get() = File(context.filesDir, DIR).apply { mkdirs() }

    fun modelFile(): File = File(dir, MODEL_NAME)

    fun isReady(): Boolean = modelFile().length() > MIN_BYTES

    fun indexPath(): File = File(dir, INDEX_NAME)

    suspend fun download(onProgress: (Float) -> Unit = {}): String? = withContext(Dispatchers.IO) {
        val target = modelFile()
        val temp = File(dir, "$MODEL_NAME.part")
        runCatching {
            val connection = (URL(MODEL_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000
                readTimeout = 60_000
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", "DubTonic")
            }
            try {
                if (connection.responseCode !in 200..299) {
                    return@runCatching "Server returned ${connection.responseCode}"
                }
                val total = connection.contentLengthLong.takeIf { it > 0 } ?: SIZE_HINT
                var copied = 0L
                connection.inputStream.use { input ->
                    temp.outputStream().buffered().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val read = input.read(buffer)
                            if (read < 0) break
                            output.write(buffer, 0, read)
                            copied += read
                            onProgress((copied.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
            } finally {
                connection.disconnect()
            }
            if (temp.length() <= MIN_BYTES) {
                temp.delete()
                return@runCatching "The downloaded model is incomplete"
            }
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.delete()
                return@runCatching "Could not store the model"
            }
            null
        }.getOrElse { error ->
            temp.delete()
            error.message ?: "Download failed"
        }
    }

    /** Deletes the model and the index; the next use starts from a clean download. */
    suspend fun deleteAll() = withContext(Dispatchers.IO) {
        runCatching { dir.deleteRecursively() }
    }

    private companion object {
        const val DIR = "smart"
        const val MODEL_NAME = "universal_sentence_encoder.tflite"
        const val INDEX_NAME = "library.idx"
        const val MIN_BYTES = 1_000_000L
        const val SIZE_HINT = 6_120_274L
        const val MODEL_URL =
            "https://storage.googleapis.com/mediapipe-models/text_embedder/" +
                "universal_sentence_encoder/float32/1/universal_sentence_encoder.tflite"
    }
}
