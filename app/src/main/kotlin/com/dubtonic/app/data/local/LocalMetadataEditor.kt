package com.dubtonic.app.data.local

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import com.dubtonic.app.data.audio.FfmpegEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.net.URI
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The editable tag fields shown by the metadata editor. */
data class TrackMetadata(
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val albumArtist: String = "",
    val year: String = "",
    val genre: String = "",
    val track: String = "",
    val disc: String = "",
    val comment: String = "",
)

/**
 * Reads and writes embedded tags on on-device files. FFmpeg does the actual rewrite with
 * stream copy (`-c copy`), so audio data is never re-encoded; the original bytes are backed
 * up in the app cache until the write-back succeeds so a failed edit leaves the file intact.
 */
@Singleton
class LocalMetadataEditor @Inject constructor(
    @ApplicationContext private val context: Context,
    private val ffmpeg: FfmpegEngine,
    private val localLibrary: LocalLibraryRepository,
) {

    suspend fun read(uri: String, extensionHint: String = ""): Result<TrackMetadata> =
        withContext(Dispatchers.IO) {
            runCatching {
                val tempDir = File(context.cacheDir, "metadata-edit").apply { mkdirs() }
                val ext = extensionFor(uri, extensionHint)
                val direct = directFile(uri)
                val input = direct ?: File(tempDir, "read-${System.nanoTime()}.$ext").also { target ->
                    val source = context.contentResolver.openInputStream(Uri.parse(uri))
                        ?: error("The file could not be opened.")
                    source.use { src -> target.outputStream().use { src.copyTo(it) } }
                }
                try {
                    val tags = ffmpeg.readTags(input).orEmpty()
                    val fallback = retrieverTags(uri)
                    val merged = fallback + tags
                    TrackMetadata(
                        title = merged["title"].orEmpty().ifBlank { fallback["title"].orEmpty() },
                        artist = merged["artist"].orEmpty().ifBlank { fallback["artist"].orEmpty() },
                        album = merged["album"].orEmpty().ifBlank { fallback["album"].orEmpty() },
                        albumArtist = merged["album_artist"].orEmpty()
                            .ifBlank { merged["albumartist"].orEmpty() }
                            .ifBlank { fallback["album_artist"].orEmpty() },
                        year = yearFrom(
                            merged["date"].orEmpty()
                                .ifBlank { merged["year"].orEmpty() }
                                .ifBlank { fallback["date"].orEmpty() },
                        ),
                        genre = merged["genre"].orEmpty().ifBlank { fallback["genre"].orEmpty() },
                        track = merged["track"].orEmpty().ifBlank { fallback["track"].orEmpty() },
                        disc = merged["disc"].orEmpty().ifBlank { fallback["disc"].orEmpty() },
                        comment = merged["comment"].orEmpty()
                            .ifBlank { merged["description"].orEmpty() }
                            .ifBlank { fallback["comment"].orEmpty() },
                    )
                } finally {
                    if (direct == null) runCatching { input.delete() }
                }
            }
        }

    suspend fun save(
        uri: String,
        extensionHint: String,
        metadata: TrackMetadata,
        cover: CoverArtEdit? = null,
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            if (!ffmpeg.available) {
                error("The bundled FFmpeg binary is not available in this build.")
            }
            val tempDir = File(context.cacheDir, "metadata-edit").apply { mkdirs() }
            val ext = extensionFor(uri, extensionHint)
            val direct = directFile(uri)
            val token = System.nanoTime()
            val input = direct ?: File(tempDir, "in-$token.$ext").also { target ->
                val source = context.contentResolver.openInputStream(Uri.parse(uri))
                    ?: error("The file could not be opened.")
                source.use { src -> target.outputStream().use { src.copyTo(it) } }
            }
            val output = File(tempDir, "out-$token.$ext")
            val backup = File(tempDir, "backup-$token.$ext")
            try {
                if (!input.isFile || input.length() == 0L) error("The source file is empty.")
                val tags = linkedMapOf(
                    "title" to metadata.title,
                    "artist" to metadata.artist,
                    "album" to metadata.album,
                    "album_artist" to metadata.albumArtist,
                    "date" to metadata.year,
                    "genre" to metadata.genre,
                    "track" to metadata.track,
                    "disc" to metadata.disc,
                    "comment" to metadata.comment,
                )
                when (val outcome = ffmpeg.writeTags(input, output, tags)) {
                    FfmpegEngine.Outcome.Success -> Unit
                    FfmpegEngine.Outcome.Unavailable -> error("FFmpeg is not available.")
                    is FfmpegEngine.Outcome.Failure -> error(outcome.message)
                    FfmpegEngine.Outcome.Skipped -> Unit
                }
                if (!output.isFile || output.length() == 0L) {
                    error("FFmpeg did not produce a valid output file.")
                }
                applyCoverArt(input, output, ext, cover)

                // Keep a copy of the original until the replacement is safely written.
                if (direct != null) {
                    direct.copyTo(backup, overwrite = true)
                    try {
                        output.inputStream().use { src ->
                            direct.outputStream().use { dst -> src.copyTo(dst) }
                        }
                    } catch (error: Exception) {
                        runCatching {
                            backup.inputStream().use { src ->
                                direct.outputStream().use { dst -> src.copyTo(dst) }
                            }
                        }
                        throw IllegalStateException(
                            "Could not write to this file: ${error.message ?: "permission denied"}",
                            error,
                        )
                    }
                } else {
                    val parsed = Uri.parse(uri)
                    val original = context.contentResolver.openInputStream(parsed)
                        ?: error("The file could not be opened for backup.")
                    original.use { src -> backup.outputStream().use { src.copyTo(it) } }
                    try {
                        val stream = context.contentResolver.openOutputStream(parsed, "wt")
                            ?: error("The file could not be opened for writing.")
                        stream.use { dst ->
                            output.inputStream().use { src -> src.copyTo(dst) }
                        }
                    } catch (error: Exception) {
                        runCatching {
                            val restore = context.contentResolver.openOutputStream(parsed, "wt")
                            restore?.use { dst ->
                                backup.inputStream().use { src -> src.copyTo(dst) }
                            }
                        }
                        throw IllegalStateException(
                            "This folder was added read-only. Re-add it in Settings → Local files " +
                                "to grant write access, then try again.",
                            error,
                        )
                    }
                }
            } finally {
                runCatching { if (direct == null) input.delete() }
                runCatching { output.delete() }
                runCatching { backup.delete() }
            }
            runCatching { localLibrary.rescan() }
            Unit
        }
    }

    /**
     * Applies a requested cover-art change to FFmpeg's tag-only remux. Common containers
     * (MP3, FLAC, M4A/MP4, Ogg Vorbis, WAV, AIFF, WMA) go through jaudiotagger with its
     * Android artwork backend; Opus has no writable picture stream in FFmpeg, so its
     * OpusTags comment is rewritten directly. Vorbis art lost by the audio-only Ogg muxer is
     * carried over from the original file when the user did not pick a new image.
     */
    private fun applyCoverArt(
        input: File,
        output: File,
        extension: String,
        cover: CoverArtEdit?,
    ) {
        val oggFamily = extension == "opus" || extension == "ogg" || extension == "oga"
        if (oggFamily && isOpusFile(output)) {
            val comment = when {
                cover?.remove == true -> null
                cover?.bytes != null -> CoverArtPictures.opusPictureComment(
                    cover.bytes,
                    cover.mimeType,
                    cover.width,
                    cover.height,
                )
                else -> OggOpusArtwork.pictureComments(input).firstOrNull()
            }
            if (cover != null || comment != null) {
                val written = OggOpusArtwork.writePictureComment(output, comment)
                if (!written && cover != null) {
                    error("Album art could not be written to this Opus file.")
                }
            }
            return
        }
        if (cover == null) {
            if (oggFamily) {
                val existing = runCatching { EmbeddedArtwork.read(input) }.getOrNull() ?: return
                runCatching { EmbeddedArtwork.write(output, existing, remove = false) }
            }
            return
        }
        EmbeddedArtwork.write(output, cover, cover.remove)
    }

    private fun isOpusFile(file: File): Boolean = runCatching {
        val header = ByteArray(256)
        file.inputStream().use { stream ->
            val read = stream.read(header)
            if (read <= 0) return@use ""
            String(header, 0, read, Charsets.ISO_8859_1)
        }.contains("OpusHead")
    }.getOrDefault(false)

    private fun directFile(uri: String): File? = runCatching {
        when {
            uri.startsWith("file://") -> File(URI(uri))
            uri.startsWith("/") -> File(uri)
            else -> null
        }
    }.getOrNull()?.takeIf { it.isFile }

    private fun retrieverTags(uri: String): Map<String, String> = runCatching {
        val parsed = Uri.parse(uri)
        MediaMetadataRetriever().use { retriever ->
            if (uri.startsWith("file://") || uri.startsWith("/")) {
                retriever.setDataSource(directFile(uri)?.absolutePath ?: parsed.path)
            } else {
                retriever.setDataSource(context, parsed)
            }
            fun key(code: Int): String? =
                retriever.extractMetadata(code)?.trim()?.takeIf { it.isNotEmpty() }
            mapOf(
                "title" to key(MediaMetadataRetriever.METADATA_KEY_TITLE),
                "artist" to key(MediaMetadataRetriever.METADATA_KEY_ARTIST),
                "album" to key(MediaMetadataRetriever.METADATA_KEY_ALBUM),
                "album_artist" to key(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST),
                "date" to key(MediaMetadataRetriever.METADATA_KEY_YEAR),
                "genre" to key(MediaMetadataRetriever.METADATA_KEY_GENRE),
                "track" to key(MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER),
                "disc" to key(MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER),
            ).mapNotNull { (name, value) -> value?.let { name to it } }.toMap()
        }
    }.getOrDefault(emptyMap())

    private fun yearFrom(raw: String): String {
        val match = YEAR_PATTERN.find(raw) ?: return raw.trim()
        return match.groupValues[1]
    }

    private fun extensionFor(uri: String, hint: String): String {
        val fromUri = runCatching {
            val parsed = Uri.parse(uri)
            val segment = parsed.lastPathSegment.orEmpty()
            segment.substringAfterLast('.', "").lowercase()
        }.getOrNull().orEmpty()
        val candidate = fromUri.ifBlank { hint.trim().lowercase() }
        return if (candidate in KNOWN_EXTENSIONS) candidate else candidate.ifBlank { "flac" }
    }

    private companion object {
        val YEAR_PATTERN = Regex("\\b(\\d{4})\\b")
        val KNOWN_EXTENSIONS = setOf(
            "mp3", "flac", "m4a", "m4b", "mp4", "aac", "alac", "wav", "wave",
            "ogg", "oga", "opus", "wma", "aiff", "aif", "mka",
        )
    }
}
