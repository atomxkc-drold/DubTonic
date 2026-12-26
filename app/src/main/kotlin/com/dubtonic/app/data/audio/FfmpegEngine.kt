package com.dubtonic.app.data.audio

import android.content.Context
import android.util.Log
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.DownloadAudioSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request

/** Result of asking ffmpeg.org whether the bundled binary is current. */
sealed interface FfmpegUpdate {
    data object Idle : FfmpegUpdate
    data object Checking : FfmpegUpdate
    data class Current(val version: String) : FfmpegUpdate
    data class Available(val current: String, val latest: String) : FfmpegUpdate
    data class Failed(val reason: String) : FfmpegUpdate
}

/**
 * Runs the FFmpeg binary bundled with the app.
 *
 * Android 10 and later forbid executing files from the app's writable data directory, so
 * the binary is packaged as `jniLibs/arm64-v8a/libffmpeg.so` (the extension only decides
 * where the package manager puts it) and executed from [Context.getApplicationInfo]'s
 * native library directory, which has the execute permission.
 *
 * The binary is audio-only and statically linked against LAME and Opus, so no extra
 * shared libraries have to ship alongside it.
 */
@Singleton
class FfmpegEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val httpClient: OkHttpClient,
) {

    sealed interface Outcome {
        data object Success : Outcome
        data object Unavailable : Outcome
        data class Failure(val message: String) : Outcome
        data object Skipped : Outcome
    }

    /** The executable, or null when this build/device has no arm64 FFmpeg payload. */
    val binary: File? by lazy {
        runCatching {
            val directory = context.applicationInfo.nativeLibraryDir ?: return@lazy null
            val packaged = File(directory, BINARY_NAME).takeIf { it.isFile }
                ?: return@lazy null
            // Extracted native libraries are normally 0755 already. The call is a no-op
            // when the directory is read-only, which is the usual case on a production APK.
            if (!packaged.canExecute()) packaged.setExecutable(true)
            packaged
        }.getOrNull()
    }

    val available: Boolean get() = binary != null

    @Volatile
    private var cachedVersion: String? = null

    /** The bundled release, e.g. "9.1". Read once from `ffmpeg -version` and cached. */
    suspend fun version(): String {
        cachedVersion?.let { return it }
        return withContext(Dispatchers.IO) {
            val value = runCatching { readVersion(binary) }.getOrDefault("unknown")
            cachedVersion = value
            value
        }
    }

    /**
     * Asks ffmpeg.org for the newest release. The binary is bundled in the APK, so this
     * reports whether a rebuild is due; it cannot swap the executable at runtime because
     * Android only allows exec from the package's native-library directory.
     */
    suspend fun checkForUpdate(): FfmpegUpdate = withContext(Dispatchers.IO) {
        val current = version()
        if (current == "unavailable" || current == "unknown") {
            return@withContext FfmpegUpdate.Failed("FFmpeg is not installed")
        }
        runCatching {
            val request = Request.Builder()
                .url(RELEASES_URL)
                .header("User-Agent", "DubTonic")
                .build()
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    return@use FfmpegUpdate.Failed("ffmpeg.org returned HTTP ${response.code}")
                }
                val versions = RELEASE_REGEX.findAll(response.body.string())
                    .map { it.groupValues[1] }
                    .distinct()
                    .toList()
                val latest = versions.maxWithOrNull(
                    Comparator { a, b -> compareVersions(a, b) },
                ) ?: return@use FfmpegUpdate.Failed("No release found")
                if (compareVersions(latest, current) > 0) {
                    FfmpegUpdate.Available(current = current, latest = latest)
                } else {
                    FfmpegUpdate.Current(current)
                }
            }
        }.getOrElse { error ->
            FfmpegUpdate.Failed(error.message ?: "Update check failed")
        }
    }

    private fun readVersion(executable: File?): String {
        if (executable == null) return "unavailable"
        val process = ProcessBuilder(executable.absolutePath, "-hide_banner", "-version")
            .redirectErrorStream(true)
            .start()
        val output = process.inputStream.bufferedReader().use { it.readText() }
        process.waitFor()
        return Regex("""ffmpeg version (\S+)""")
            .find(output)
            ?.groupValues
            ?.get(1)
            ?.substringBefore('-')
            ?.takeIf { it.isNotBlank() }
            ?: "unknown"
    }

    private fun compareVersions(left: String, right: String): Int {
        val a = left.split('.').mapNotNull(String::toIntOrNull)
        val b = right.split('.').mapNotNull(String::toIntOrNull)
        for (index in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(index) { 0 }
            val y = b.getOrElse(index) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    /**
     * Re-encodes [input] into [output] using the user's download settings.
     *
     * [onProgress] receives 0..1 while the encode runs. The source's own format, rate and
     * channels are only used to skip a pointless re-encode; FFmpeg reads the real values
     * from the file itself.
     */
    suspend fun convert(
        input: File,
        output: File,
        settings: DownloadAudioSettings,
        sourceFormat: String?,
        sourceBitrateKbps: Int?,
        sourceSampleRateHz: Int?,
        sourceChannels: Int?,
        sourceBitDepth: Int?,
        durationMs: Long?,
        onProgress: (Float) -> Unit = {},
    ): Outcome = withContext(Dispatchers.IO) {
        if (settings.codec == AudioCodec.ORIGINAL) return@withContext Outcome.Skipped
        val executable = binary ?: return@withContext Outcome.Unavailable
        // SettingsEngine already clamps these, but a hand-edited file must not send an
        // unsupported rate to an encoder (Opus has no 44.1 kHz mode, LAME stops at 48 kHz).
        val safe = settings.copy(
            bitrateKbps = settings.codec.coerceBitrate(settings.bitrateKbps),
            sampleRateHz = DownloadAudioSettings.coerceSampleRate(
                settings.codec,
                settings.sampleRateHz,
            ),
            channels = settings.channels.coerceIn(0, 2),
            bitDepth = DownloadAudioSettings.coerceBitDepth(
                settings.codec,
                settings.bitDepth,
            ),
        )
        if (isAlreadyTarget(
                settings = safe,
                sourceFormat = sourceFormat,
                sourceBitrateKbps = sourceBitrateKbps,
                sourceSampleRateHz = sourceSampleRateHz,
                sourceChannels = sourceChannels,
                sourceBitDepth = sourceBitDepth,
            )
        ) {
            return@withContext Outcome.Skipped
        }

        val arguments = buildArguments(input, output, safe, sourceSampleRateHz, sourceBitDepth)
        Log.i(TAG, "ffmpeg ${arguments.joinToString(" ")}")
        val process = try {
            ProcessBuilder(listOf(executable.absolutePath) + arguments)
                .redirectErrorStream(false)
                .start()
        } catch (error: Exception) {
            return@withContext Outcome.Failure(
                error.message ?: "FFmpeg could not be started",
            )
        }

        val job = coroutineContext[Job]
        val cancellation = job?.invokeOnCompletion { runCatching { process.destroy() } }
        val lastError = StringBuilder()
        val errorReader = Thread {
            runCatching {
                process.errorStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(lastError) {
                            lastError.append(line).append('\n')
                            // Keep the tail only; a bad filter graph can be chatty.
                            if (lastError.length > MAX_ERROR_CHARS) {
                                lastError.delete(0, lastError.length - MAX_ERROR_CHARS)
                            }
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "ffmpeg-stderr"
            start()
        }

        try {
            var lastFraction = -1f
            process.inputStream.bufferedReader().useLines { lines ->
                for (line in lines) {
                    if (!line.startsWith("out_time_us=")) continue
                    val micros = line.substringAfter('=').toLongOrNull() ?: continue
                    val total = durationMs?.takeIf { it > 0 }?.times(1_000L)
                        ?: continue
                    val fraction = (micros.toFloat() / total).coerceIn(0f, 1f)
                    // Two-decimal throttle: enough movement without waking the UI per line.
                    if (fraction - lastFraction >= 0.01f || fraction >= 1f) {
                        lastFraction = fraction
                        onProgress(fraction)
                    }
                }
            }
            val exit = process.waitFor()
            errorReader.join(ERROR_JOIN_MS)
            if (exit != 0) {
                val detail = synchronized(lastError) {
                    lastError.toString().trim().lines().lastOrNull { it.isNotBlank() }
                }
                Outcome.Failure(detail ?: "FFmpeg exited with code $exit")
            } else if (!output.isFile || output.length() == 0L) {
                Outcome.Failure("FFmpeg produced an empty file")
            } else {
                Outcome.Success
            }
        } finally {
            cancellation?.dispose()
            runCatching { process.destroy() }
        }
    }

    /**
     * Reads the container's tags as a lowercase key → value map via FFmpeg's ffmetadata
     * muxer. Returns null when FFmpeg is unavailable or cannot parse the file.
     */
    suspend fun readTags(input: File): Map<String, String>? = withContext(Dispatchers.IO) {
        val executable = binary ?: return@withContext null
        runCatching {
            val process = ProcessBuilder(
                executable.absolutePath,
                "-hide_banner",
                "-nostdin",
                "-v",
                "error",
                "-i",
                input.absolutePath,
                "-f",
                "ffmetadata",
                "-",
            ).redirectErrorStream(false).start()
            val errorReader = Thread {
                runCatching { process.errorStream.bufferedReader().use { it.readText() } }
            }.apply { isDaemon = true; start() }
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exit = process.waitFor()
            errorReader.join(1_000L)
            if (exit != 0) return@runCatching null
            parseFfmetadata(output)
        }.getOrNull()
    }

    /**
     * Rewrites only the container tags, copying every audio/video stream bit-for-bit.
     * [output] must carry the same extension as the source so FFmpeg picks the muxer.
     */
    suspend fun writeTags(
        input: File,
        output: File,
        tags: Map<String, String>,
    ): Outcome = withContext(Dispatchers.IO) {
        val executable = binary ?: return@withContext Outcome.Unavailable
        // The Ogg/Opus muxer is audio-only: an embedded cover arrives as an attached-picture
        // video stream, and copying it into `-f opus` fails with "Could not write header".
        // Those containers also keep their tags on the audio stream rather than the format,
        // so every tag is written to both the format and the first audio stream.
        val extension = output.extension.lowercase()
        val audioOnlyContainer = extension == "opus" || extension == "ogg" || extension == "oga"
        val arguments = buildList {
            addAll(listOf("-hide_banner", "-nostdin", "-y", "-loglevel", "error"))
            addAll(listOf("-i", input.absolutePath))
            add("-map")
            add("0:a?")
            if (!audioOnlyContainer) {
                addAll(listOf("-map", "0:v?"))
            }
            addAll(listOf("-map_metadata", "0", "-c", "copy"))
            tags.forEach { (key, value) ->
                val clean = value.replace('\n', ' ').trim()
                add("-metadata")
                add("$key=$clean")
                add("-metadata:s:a:0")
                add("$key=$clean")
            }
            add(output.absolutePath)
        }
        Log.i(TAG, "ffmpeg ${arguments.joinToString(" ")}")
        val process = try {
            ProcessBuilder(listOf(executable.absolutePath) + arguments)
                .redirectErrorStream(false)
                .start()
        } catch (error: Exception) {
            return@withContext Outcome.Failure(
                error.message ?: "FFmpeg could not be started",
            )
        }
        val lastError = StringBuilder()
        val errorReader = Thread {
            runCatching {
                process.errorStream.bufferedReader().useLines { lines ->
                    lines.forEach { line ->
                        synchronized(lastError) {
                            lastError.append(line).append('\n')
                            if (lastError.length > MAX_ERROR_CHARS) {
                                lastError.delete(0, lastError.length - MAX_ERROR_CHARS)
                            }
                        }
                    }
                }
            }
        }.apply {
            isDaemon = true
            name = "ffmpeg-tags-stderr"
            start()
        }
        return@withContext try {
            val exit = process.waitFor()
            errorReader.join(ERROR_JOIN_MS)
            if (exit != 0) {
                val detail = synchronized(lastError) {
                    lastError.toString().trim().lines().lastOrNull { it.isNotBlank() }
                }
                Outcome.Failure(detail ?: "FFmpeg exited with code $exit")
            } else if (!output.isFile || output.length() == 0L) {
                Outcome.Failure("FFmpeg produced an empty file")
            } else {
                Outcome.Success
            }
        } finally {
            runCatching { process.destroy() }
        }
    }

    private fun parseFfmetadata(raw: String): Map<String, String> {
        val tags = LinkedHashMap<String, String>()
        for (line in raw.lineSequence()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("[")) break
            if (trimmed.isEmpty() || trimmed.startsWith(";") || !trimmed.contains('=')) continue
            val key = trimmed.substringBefore('=').trim().lowercase()
            val value = unescapeFfmetadata(trimmed.substringAfter('=').trim())
            if (key.isNotBlank() && value.isNotBlank()) tags[key] = value
        }
        return tags
    }

    private fun unescapeFfmetadata(value: String): String {
        val builder = StringBuilder(value.length)
        var escaped = false
        value.forEach { char ->
            if (escaped) {
                builder.append(
                    when (char) {
                        'n' -> '\n'
                        't' -> '\t'
                        else -> char
                    },
                )
                escaped = false
            } else if (char == '\\') {
                escaped = true
            } else {
                builder.append(char)
            }
        }
        if (escaped) builder.append('\\')
        return builder.toString()
    }

    private fun buildArguments(
        input: File,
        output: File,
        settings: DownloadAudioSettings,
        sourceSampleRateHz: Int?,
        sourceBitDepth: Int?,
    ): List<String> = buildList {
        // Opus only accepts 8/12/16/24/48 kHz and LAME stops at 48 kHz, so "Source" cannot
        // be passed through blindly to a lossy encoder. Lossless keeps the file's own rate.
        val outputRate = when {
            settings.sampleRateHz > 0 -> settings.sampleRateHz
            settings.codec.isLossless -> 0
            sourceSampleRateHz != null ->
                DownloadAudioSettings.coerceSampleRate(settings.codec, sourceSampleRateHz)
            else -> 48_000
        }
        add("-hide_banner")
        add("-nostdin")
        add("-y")
        add("-loglevel")
        add("error")
        add("-i")
        add(input.absolutePath)
        // One audio stream, no video/attached pictures, but keep tags such as title,
        // artist, album and track number.
        add("-map")
        add("0:a:0")
        add("-map_metadata")
        add("0")
        add("-vn")
        add("-sn")
        add("-dn")
        when (settings.codec) {
            AudioCodec.MP3 -> {
                addAll(listOf("-c:a", "libmp3lame", "-b:a", "${settings.bitrateKbps}k"))
                addAll(listOf("-id3v2_version", "3"))
                addAll(listOf("-f", "mp3"))
            }
            AudioCodec.AAC -> {
                addAll(listOf("-c:a", "aac", "-b:a", "${settings.bitrateKbps}k"))
                addAll(listOf("-movflags", "+faststart", "-f", "ipod"))
            }
            AudioCodec.OPUS -> {
                addAll(
                    listOf(
                        "-c:a", "libopus",
                        "-b:a", "${settings.bitrateKbps}k",
                        "-vbr", "on",
                        "-compression_level", "10",
                        "-f", "opus",
                    ),
                )
            }
            AudioCodec.FLAC -> {
                val depth = when {
                    settings.bitDepth == 16 -> 16
                    settings.bitDepth >= 24 -> 24
                    sourceBitDepth != null -> if (sourceBitDepth >= 24) 24 else 16
                    else -> 0
                }
                when (depth) {
                    16 -> addAll(listOf("-sample_fmt", "s16"))
                    24 -> addAll(
                        listOf("-sample_fmt", "s32", "-bits_per_raw_sample", "24"),
                    )
                }
                addAll(listOf("-c:a", "flac", "-compression_level", "8", "-f", "flac"))
            }
            AudioCodec.WAV -> {
                val depth = when {
                    settings.bitDepth > 0 -> settings.bitDepth
                    sourceBitDepth != null -> when {
                        sourceBitDepth >= 32 -> 32
                        sourceBitDepth >= 24 -> 24
                        else -> 16
                    }
                    else -> 16
                }
                val codec = when (depth) {
                    32 -> "pcm_s32le"
                    24 -> "pcm_s24le"
                    else -> "pcm_s16le"
                }
                addAll(listOf("-c:a", codec, "-f", "wav"))
            }
            AudioCodec.ORIGINAL -> Unit
        }
        if (outputRate > 0) {
            add("-ar")
            add(outputRate.toString())
        }
        if (settings.channels > 0) {
            add("-ac")
            add(settings.channels.toString())
        }
        addAll(listOf("-progress", "pipe:1", "-nostats", output.absolutePath))
    }

    /** True when re-encoding would only degrade an already identical file. */
    private fun isAlreadyTarget(
        settings: DownloadAudioSettings,
        sourceFormat: String?,
        sourceBitrateKbps: Int?,
        sourceSampleRateHz: Int?,
        sourceChannels: Int?,
        sourceBitDepth: Int?,
    ): Boolean {
        if (!sourceFormat.sameCodec(settings.codec)) return false
        if (settings.sampleRateHz > 0 && settings.sampleRateHz != sourceSampleRateHz) return false
        if (settings.channels > 0 && settings.channels != sourceChannels) return false
        // Lossy sources are only skipped when the requested bitrate is the one they already
        // carry; asking for anything else means the user wants a new encode.
        if (!settings.codec.isLossless) {
            return sourceBitrateKbps != null && sourceBitrateKbps == settings.bitrateKbps
        }
        if (settings.bitDepth > 0 && settings.bitDepth != sourceBitDepth) return false
        return true
    }

    private fun String?.sameCodec(codec: AudioCodec): Boolean {
        val value = this?.lowercase()?.trim().orEmpty()
        return when (codec) {
            AudioCodec.MP3 -> value == "mp3"
            AudioCodec.AAC -> value == "aac"
            AudioCodec.OPUS -> value == "opus"
            AudioCodec.FLAC -> value == "flac"
            AudioCodec.WAV -> value == "wav"
            AudioCodec.ORIGINAL -> true
        }
    }

    /** File extension for the chosen codec, used for the final download name. */
    fun extensionFor(codec: AudioCodec): String = when (codec) {
        AudioCodec.MP3 -> "mp3"
        AudioCodec.AAC -> "m4a"
        AudioCodec.OPUS -> "opus"
        AudioCodec.FLAC -> "flac"
        AudioCodec.WAV -> "wav"
        AudioCodec.ORIGINAL -> "audio"
    }

    private companion object {
        const val TAG = "DubTonicFfmpeg"
        const val BINARY_NAME = "libffmpeg.so"
        const val MAX_ERROR_CHARS = 4_000
        const val ERROR_JOIN_MS = 1_000L
        const val RELEASES_URL = "https://ffmpeg.org/releases/"
        val RELEASE_REGEX = Regex("""ffmpeg-(\d+(?:\.\d+){1,3})\.tar\.xz""")
    }
}
