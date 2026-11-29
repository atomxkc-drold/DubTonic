package com.androidharness.musicplayer.data.repository

import java.io.File
import java.io.RandomAccessFile

/**
 * Decides whether an already downloaded file may serve playback.
 *
 * A stale `localUri` used to be trusted blindly, so a download that was evicted,
 * truncated or written for a different codec played as noise instead of falling back to
 * the stream. A local copy now has to exist, hold at least one byte, and carry a container
 * signature that matches the extension the server gave the track. A mismatch (an XML error
 * page saved as `.flac`, a half-written file) is exactly what the decoder turns into a loud
 * burst of noise, so those files are ignored and the stream is used instead.
 *
 * `network.preferLocalCopy` is the user's escape hatch for a stale or corrupt download:
 * turning it off forces the stream URL even when a local file exists.
 */
object PlaybackSource {

    fun localFor(localUri: String?, preferLocalCopy: Boolean): String? {
        if (!preferLocalCopy) return null
        val uri = localUri?.takeIf { it.isNotBlank() } ?: return null

        val path = when {
            uri.startsWith("file://") -> uri.removePrefix("file://")
            uri.startsWith("/") -> uri
            // content:// and other providers cannot be checked cheaply; trust them.
            else -> return uri
        }

        val file = File(path)
        if (!file.isFile || file.length() <= 0L) return null
        if (!signatureMatches(file)) return null
        return uri
    }

    /**
     * Compares the first bytes of the file with the container its extension promises.
     * Unknown extensions, and files too short to sniff, pass through unchanged.
     */
    private fun signatureMatches(file: File): Boolean {
        val extension = file.name.substringAfterLast('.', missingDelimiterValue = "").lowercase()
        val matchers = SIGNATURES[extension] ?: return true
        val header = readHeader(file) ?: return false
        return matchers.any { matcher -> matcher(header) }
    }

    private fun readHeader(file: File): ByteArray? = runCatching {
        RandomAccessFile(file, "r").use { handle ->
            val buffer = ByteArray(HEADER_BYTES)
            val read = handle.read(buffer)
            if (read <= 0) null else buffer.copyOf(read)
        }
    }.getOrNull()

    private typealias Matcher = (ByteArray) -> Boolean

    private fun ascii(value: String, offset: Int = 0): Matcher = { header ->
        header.size >= offset + value.length &&
            value.indices.all { header[offset + it] == value[it].code.toByte() }
    }

    private fun bytes(offset: Int = 0, vararg values: Int): Matcher = { header ->
        header.size >= offset + values.size &&
            values.indices.all { header[offset + it] == values[it].toByte() }
    }

    /** Raw MPEG audio frame: 0xFF followed by 0b111xxxxx. */
    private val mpegFrame: Matcher = { header ->
        header.size >= 2 &&
            header[0] == 0xFF.toByte() &&
            (header[1].toInt() and 0xE0) == 0xE0
    }

    private val id3: Matcher = ascii("ID3")
    private val flac: Matcher = ascii("fLaC")
    private val ogg: Matcher = ascii("OggS")
    private val mp4Brand: Matcher = ascii("ftyp", offset = 4)
    private val riff: Matcher = ascii("RIFF")
    private val adts: Matcher = bytes(0, 0xFF, 0xF1) // MPEG-4 ADTS, 44.1 kHz stereo
    private val asf: Matcher = bytes(0, 0x30, 0x26, 0xB2, 0x75)

    private val SIGNATURES: Map<String, List<Matcher>> = mapOf(
        "mp3" to listOf(id3, mpegFrame),
        "flac" to listOf(flac),
        "ogg" to listOf(ogg),
        "opus" to listOf(ogg),
        "oga" to listOf(ogg),
        "m4a" to listOf(mp4Brand),
        "mp4" to listOf(mp4Brand),
        "alac" to listOf(mp4Brand),
        "aac" to listOf(adts, mp4Brand, ascii("ADIF")),
        "wav" to listOf(riff),
        "wma" to listOf(asf),
    )

    private const val HEADER_BYTES = 12
}
