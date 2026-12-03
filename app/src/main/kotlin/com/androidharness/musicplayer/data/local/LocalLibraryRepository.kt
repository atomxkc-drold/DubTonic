package com.androidharness.musicplayer.data.local

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.os.Build
import android.net.Uri
import android.provider.DocumentsContract
import com.androidharness.musicplayer.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

/** One playable file found inside a folder the user granted through SAF. */
data class LocalTrack(
    val uri: String,
    val title: String,
    val artist: String,
    val album: String,
    /** Container family used for the grouping in Settings: FLAC, MP3, M4A, … */
    val codec: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val bitrateKbps: Int? = null,
    val sampleRateHz: Int? = null,
    val bitsPerSample: Int? = null,
    /** Embedded cover art, copied once into the app cache and exposed as a file URI. */
    val artworkUri: String? = null,
    val year: Int? = null,
    val genre: String? = null,
)

data class LocalFolder(val uri: String, val name: String)

/**
 * Projects an on-device file onto the library [Track] shape, so artist, album, dial and
 * quality code paths treat local music exactly like a server track. The URI doubles as the
 * id, which is what the media session already uses.
 */
fun LocalTrack.toTrack(): com.androidharness.musicplayer.core.model.Track =
    com.androidharness.musicplayer.core.model.Track(
        id = uri,
        title = title,
        artist = artist,
        album = album,
        albumId = "local-album:${album.lowercase()}|${artist.lowercase()}",
        artistId = "local-artist:${artist.lowercase()}",
        durationMs = durationMs,
        trackNumber = null,
        discNumber = null,
        year = year,
        genre = genre,
        bitrateKbps = bitrateKbps,
        sampleRateHz = sampleRateHz,
        channels = null,
        format = codec.lowercase(),
        sizeBytes = sizeBytes,
        coverArtId = null,
        isFavorite = false,
        rating = 0,
        serverPlayCount = 0,
        isDownloaded = true,
        localUri = uri,
        bitsPerSample = bitsPerSample,
    )

data class LocalLibraryState(
    val folders: List<LocalFolder> = emptyList(),
    val tracks: List<LocalTrack> = emptyList(),
    val scanning: Boolean = false,
    val found: Int = 0,
) {
    val total: Int get() = tracks.size

    /** Codec to song count, biggest group first. */
    val byCodec: List<Pair<String, Int>>
        get() = tracks.groupingBy { it.codec }
            .eachCount()
            .toList()
            .sortedWith(compareByDescending<Pair<String, Int>> { it.second }.thenBy { it.first })
}

/**
 * Reads audio files from the folders the user picked with the system folder picker.
 *
 * Nothing is copied or imported: the tree URIs are persisted in settings, every scan walks
 * the document trees through [DocumentsContract] and the tracks keep their content URIs, so
 * ExoPlayer plays the original file in whatever format the device can decode.
 */
@Singleton
class LocalLibraryRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settings: SettingsRepository,
) {

    private val _state = MutableStateFlow(LocalLibraryState())
    val state: StateFlow<LocalLibraryState> = _state.asStateFlow()

    suspend fun addFolder(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        val value = uri.toString()
        val current = settings.settings.first().localFolders
        if (value !in current) {
            settings.update { it.copy(localFolders = current + value) }
        }
        rescan()
    }

    suspend fun removeFolder(uri: String) {
        val current = settings.settings.first().localFolders.filterNot { it == uri }
        settings.update { it.copy(localFolders = current) }
        runCatching {
            context.contentResolver.releasePersistableUriPermission(
                Uri.parse(uri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        rescan()
    }

    /** Walks every granted folder again; safe to call when nothing is granted. */
    suspend fun rescan() = withContext(Dispatchers.IO) {
        val folders = settings.settings.first().localFolders
        _state.update { current ->
            current.copy(
                folders = folders.map { LocalFolder(it, labelFor(it)) },
                scanning = folders.isNotEmpty(),
                found = 0,
            )
        }
        if (folders.isEmpty()) {
            _state.update { it.copy(tracks = emptyList(), scanning = false) }
            return@withContext
        }

        val found = mutableListOf<LocalTrack>()
        folders.forEach { folder -> scanTree(Uri.parse(folder), found) }
        _state.update {
            it.copy(
                tracks = found.sortedBy { track -> track.title.lowercase() },
                scanning = false,
                found = found.size,
            )
        }
    }

    private fun scanTree(tree: Uri, out: MutableList<LocalTrack>) {
        val rootId = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull() ?: return
        val queue = ArrayDeque<String>().apply { add(rootId) }
        val visited = HashSet<String>()

        while (queue.isNotEmpty()) {
            val parentId = queue.removeFirst()
            if (!visited.add(parentId)) continue
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentId)

            runCatching {
                context.contentResolver.query(children, PROJECTION, null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val documentId = cursor.getString(0) ?: continue
                        val name = cursor.getString(1) ?: continue
                        val mime = cursor.getString(2).orEmpty()
                        val size = cursor.getLong(3)

                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            queue.add(documentId)
                            continue
                        }
                        val extension = name.substringAfterLast('.', "").lowercase()
                        if (!mime.startsWith("audio/") && extension !in AUDIO_EXTENSIONS) continue

                        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)
                        out.add(readTrack(uri, name, extension, size))
                        _state.update { it.copy(found = out.size) }
                    }
                }
            }
        }
    }

    private fun readTrack(uri: Uri, name: String, extension: String, sizeBytes: Long): LocalTrack {
        var title = name.substringBeforeLast('.').ifBlank { name }
        var artist = ""
        var album = ""
        var duration = 0L
        var bitrate: Int? = null
        var sampleRate: Int? = null
        var bits: Int? = null
        var artwork: String? = null
        var year: Int? = null
        var genre: String? = null

        runCatching {
            MediaMetadataRetriever().use { retriever ->
                retriever.setDataSource(context, uri)
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }?.let { title = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() }?.let { artist = it }
                retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() }?.let { album = it }
                duration = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull() ?: 0L
                bitrate = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)
                    ?.toIntOrNull()?.div(1000)?.takeIf { it > 0 }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    sampleRate = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)
                        ?.toIntOrNull()?.takeIf { it > 0 }
                    bits = retriever
                        .extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)
                        ?.toIntOrNull()?.takeIf { it > 0 }
                }
                artwork = cacheArtwork(retriever.embeddedPicture, uri)
                year = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_YEAR)
                    ?.toIntOrNull()?.takeIf { it in 1880..2100 }
                genre = retriever
                    .extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.trim()?.takeIf { it.isNotBlank() }
            }
        }

        return LocalTrack(
            uri = uri.toString(),
            title = title,
            artist = artist,
            album = album,
            codec = codecLabel(extension),
            durationMs = duration,
            sizeBytes = sizeBytes.coerceAtLeast(0L),
            bitrateKbps = bitrate,
            sampleRateHz = sampleRate,
            bitsPerSample = bits,
            artworkUri = artwork,
            year = year,
            genre = genre,
        )
    }

    /** Embedded art is written once to the cache, so the list can draw it like a cover URL. */
    private fun cacheArtwork(bytes: ByteArray?, uri: Uri): String? {
        if (bytes == null || bytes.isEmpty()) return null
        return runCatching {
            val file = File(artworkDir(), "${uri.toString().hashCode()}.img")
            if (!file.exists() || file.length() == 0L) file.writeBytes(bytes)
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    private fun artworkDir(): File = File(context.cacheDir, "local-artwork").apply { mkdirs() }

    private fun labelFor(treeUri: String): String {
        val uri = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return treeUri
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        val tail = documentId?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
            ?: documentId?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        return if (tail.isNullOrBlank()) "Device folder" else tail
    }

    fun trackByUri(uri: String): LocalTrack? =
        _state.value.tracks.firstOrNull { it.uri == uri }

    /** Reads the persisted grants without triggering a scan. */
    suspend fun refreshFolders() {
        val folders = settings.settings.first().localFolders
        _state.update { it.copy(folders = folders.map { uri -> LocalFolder(uri, labelFor(uri)) }) }
    }

    private companion object {
        val PROJECTION = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
        )

        /** Everything ExoPlayer can normally decode on Android, plus the odd lossless set. */
        val AUDIO_EXTENSIONS = setOf(
            "flac", "mp3", "m4a", "m4b", "mp4", "aac", "alac", "wav", "wave",
            "ogg", "oga", "opus", "wma", "aiff", "aif", "ape", "dsf", "dff",
            "mka", "amr", "m4p",
        )

        fun codecLabel(extension: String): String = when (extension) {
            "flac" -> "FLAC"
            "mp3" -> "MP3"
            "m4a", "m4b", "m4p" -> "M4A"
            "mp4" -> "MP4"
            "aac" -> "AAC"
            "alac" -> "ALAC"
            "wav", "wave" -> "WAV"
            "ogg", "oga" -> "OGG"
            "opus" -> "OPUS"
            "wma" -> "WMA"
            "aiff", "aif" -> "AIFF"
            "ape" -> "APE"
            "dsf", "dff" -> "DSD"
            "mka" -> "MKA"
            "amr" -> "AMR"
            else -> "OTHER"
        }
    }
}
