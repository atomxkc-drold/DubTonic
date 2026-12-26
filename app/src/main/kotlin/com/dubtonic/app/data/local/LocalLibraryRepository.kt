package com.dubtonic.app.data.local

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.os.Build
import android.os.Environment
import android.net.Uri
import android.provider.DocumentsContract
import com.dubtonic.app.data.canonical.CanonicalLibrary
import com.dubtonic.app.data.local.dao.TrackDao

import com.dubtonic.app.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    /** Canonical identity after the library indexer links this file to Subsonic. */
    val canonicalId: String? = null,
)

data class LocalFolder(val uri: String, val name: String)

/**
 * Projects an on-device file onto the library [Track] shape, so artist, album, dial and
 * quality code paths treat local music exactly like a server track. The URI doubles as the
 * id, which is what the media session already uses.
 */
fun LocalTrack.toTrack(): com.dubtonic.app.core.model.Track =
    com.dubtonic.app.core.model.Track(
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
        // The cached artwork file, passed through as-is by SubsonicUrls.coverArtUrl.
        coverArtId = artworkUri,
        isFavorite = false,
        rating = 0f,
        serverPlayCount = 0,
        isDownloaded = true,
        localUri = uri,
        bitsPerSample = bitsPerSample,
        canonicalId = canonicalId,
        audioSources = setOf(com.dubtonic.app.core.model.AudioSourceType.LOCAL),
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
    private val canonicalLibrary: CanonicalLibrary,
    private val trackDao: TrackDao,
) {

    private val _state = MutableStateFlow(LocalLibraryState())
    val state: StateFlow<LocalLibraryState> = _state.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val scanGate = Mutex()

    init {
        // The scanned list lives in memory only, so every cold start begins empty even
        // though the folder grants are persisted. Walk them once here: this is the single
        // owner of the scan, so Home, Library and Settings all get the files without the
        // user having to press rescan.
        scope.launch {
            // Favourites, artwork and canonical ids keep changing after a Subsonic sync, so
            // re-stamp the in-memory rows whenever the index publishes a new snapshot.
            canonicalLibrary.index.collect { index ->
                _state.update { current ->
                    if (current.tracks.isEmpty()) return@update current
                    current.copy(
                        tracks = current.tracks.map { track ->
                            track.copy(canonicalId = index.canonicalOf(track.uri) ?: track.canonicalId)
                        },
                    )
                }
                // Local files that now share a server track are represented by that
                // server row; drop the standalone copy so the library stays unified.
                _state.value.tracks.forEach { track ->
                    val unified = track.canonicalId?.let { index.tracks[it] }
                    if (unified != null && unified.sources.contains(com.dubtonic.app.core.model.AudioSourceType.SUBSONIC)) {
                        scope.launch { runCatching { trackDao.deleteById(track.uri) } }
                    }
                }
            }
        }
        scope.launch {
            runCatching { seedDefaultFolderOnce() }
            runCatching { rescan() }
        }
    }

    suspend fun addFolder(uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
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
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        }
        rescan()
    }

    /**
     * Adds a folder by filesystem path, for people whose music lives in a known place and
     * who do not want to pick it through the document tree every time. A leading `/Music/…`
     * is resolved against the primary external storage, so both `/Music/SpotifFlac` and the
     * full `/storage/emulated/0/Music/SpotifFlac` work.
     */
    suspend fun addPath(rawPath: String) {
        val directory = resolveDirectory(rawPath) ?: return
        val value = directory.toURI().toString()
        val current = settings.settings.first().localFolders
        if (value !in current) {
            settings.update { it.copy(localFolders = current + value) }
        }
        rescan()
    }

    /** Walks every granted folder again; safe to call when nothing is granted. */
    suspend fun rescan() = withContext(Dispatchers.IO) {
        // One walk at a time: the startup scan, a folder change and a manual rescan can
        // otherwise overlap and fight over the same state.
        scanGate.withLock { walkFolders() }
    }

    private suspend fun walkFolders() {
        val folders = settings.settings.first().localFolders
        _state.update { current ->
            current.copy(
                folders = folders.map { LocalFolder(it, labelFor(it)) },
                scanning = folders.isNotEmpty(),
                found = 0,
            )
        }
        if (folders.isEmpty()) {
            runCatching { canonicalLibrary.indexLocal(emptyList()) }
            _state.update { it.copy(tracks = emptyList(), scanning = false) }
            return
        }

        val found = mutableListOf<LocalTrack>()
        val folderCovers = HashMap<String, Uri>()
        val folderOf = HashMap<String, String>()
        folders.forEach { folder ->
            val directory = directDirectory(folder)
            if (directory != null) {
                scanDirectory(directory, found, folderCovers, folderOf)
            } else {
                scanTree(Uri.parse(folder), found, folderCovers, folderOf)
            }
        }
        // The same file can be reachable twice — a SAF tree and a plain path, or two
        // document providers over the same directory. Keep one row per identical recording
        // so the library never shows twins of the same physical song.
        val unique = found.distinctBy { track ->
            listOf(
                track.title.trim().lowercase(),
                track.artist.trim().lowercase(),
                track.album.trim().lowercase(),
                track.durationMs,
                track.sizeBytes,
            )
        }
        // Files without embedded art borrow the cover image sitting beside them.
        val covered = unique.map { track ->
            if (track.artworkUri != null) return@map track
            val folderId = folderOf[track.uri] ?: return@map track
            val cover = folderCovers[folderId] ?: return@map track
            track.copy(artworkUri = cacheFolderCover(folderId, cover))
        }
        val canonicalIds = runCatching { canonicalLibrary.indexLocal(covered) }
            .getOrDefault(emptyMap())
        val indexed = covered.map { track -> track.copy(canonicalId = canonicalIds[track.uri]) }
        // Persist standalone local files in the shared tracks table so they participate
        // in playlists, play history and search exactly like server/downloaded songs.
        val snapshot = canonicalLibrary.index.value
        // Batch the Room writes: upserting one row per file caused thousands of separate
        // transactions and re-emitted the whole tracks table after every single file.
        val toUpsert = mutableListOf<com.dubtonic.app.data.local.entity.TrackEntity>()
        val toDelete = mutableListOf<String>()
        indexed.forEach { track ->
            val unified = track.canonicalId?.let { snapshot.tracks[it] }
            val linkedToServer = unified?.sources?.contains(com.dubtonic.app.core.model.AudioSourceType.SUBSONIC) == true
            if (linkedToServer) {
                toDelete += track.uri
            } else {
                toUpsert += track.toTrack().toEntity()
            }
        }
        runCatching {
            if (toUpsert.isNotEmpty()) trackDao.upsertAll(toUpsert)
            if (toDelete.isNotEmpty()) trackDao.deleteByIds(toDelete)
        }
        _state.update {
            it.copy(
                tracks = indexed.sortedBy { track -> track.title.lowercase() },
                scanning = false,
                found = indexed.size,
            )
        }
    }

    private fun cacheFolderCover(folderId: String, cover: Uri): String? = runCatching {
        val file = File(artworkDir(), "folder-${folderId.hashCode()}.img")
        val input = context.contentResolver.openInputStream(cover) ?: error("cover unreadable")
        input.use { source -> file.outputStream().use { source.copyTo(it) } }
        Uri.fromFile(file).toString()
    }.getOrNull()

    private fun scanTree(
        tree: Uri,
        out: MutableList<LocalTrack>,
        folderCovers: MutableMap<String, Uri>,
        folderOf: MutableMap<String, String>,
    ) {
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
                        val uri = DocumentsContract.buildDocumentUriUsingTree(tree, documentId)

                        if (extension in IMAGE_EXTENSIONS) {
                            val base = name.substringBeforeLast('.').lowercase()
                            if (base in COVER_NAMES) folderCovers.putIfAbsent(parentId, uri)
                            continue
                        }
                        if (!mime.startsWith("audio/") && extension !in AUDIO_EXTENSIONS) continue

                        val track = readTrack(uri, name, extension, size)
                        out.add(track)
                        folderOf[track.uri] = parentId
                        // Throttle the scan counter: per-file emissions cascaded a full
                        // library remap through Home and Library on every file.
                        if (out.size % 16 == 0) _state.update { it.copy(found = out.size) }
                    }
                }
            }
        }
    }

    /**
     * Filesystem twin of [scanTree] for folders added by absolute path. It mirrors the same
     * audio/cover rules so a path folder behaves exactly like a picked SAF tree.
     */
    private fun scanDirectory(
        root: File,
        out: MutableList<LocalTrack>,
        folderCovers: MutableMap<String, Uri>,
        folderOf: MutableMap<String, String>,
    ) {
        val queue = ArrayDeque<File>().apply { add(root) }
        val visited = HashSet<String>()
        while (queue.isNotEmpty()) {
            val directory = queue.removeFirst()
            val folderKey = directory.absolutePath
            if (!visited.add(folderKey)) continue
            val children = runCatching { directory.listFiles() }.getOrNull() ?: continue
            children.forEach { child ->
                if (child.isDirectory) {
                    queue.add(child)
                    return@forEach
                }
                val name = child.name
                val extension = name.substringAfterLast('.', "").lowercase()
                val uri = Uri.fromFile(child)
                if (extension in IMAGE_EXTENSIONS) {
                    val base = name.substringBeforeLast('.').lowercase()
                    if (base in COVER_NAMES) folderCovers.putIfAbsent(folderKey, uri)
                    return@forEach
                }
                if (extension !in AUDIO_EXTENSIONS) return@forEach
                val track = readTrack(uri, name, extension, child.length())
                out.add(track)
                folderOf[track.uri] = folderKey
                if (out.size % 16 == 0) _state.update { it.copy(found = out.size) }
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

    /**
     * Embedded art is copied into app storage so lists can draw it like a cover URL. The file
     * name includes a content hash: editing a track's cover writes a new file and URL, which
     * also busts Coil's memory/disk cache for the old picture. Stale copies for the same track
     * are removed.
     */
    private fun cacheArtwork(bytes: ByteArray?, uri: Uri): String? {
        if (bytes == null || bytes.isEmpty()) {
            removeCachedArtwork(uri)
            return null
        }
        return runCatching {
            val dir = artworkDir()
            val prefix = "${uri.toString().hashCode()}-"
            val name = prefix + bytes.contentHashCode() + ".img"
            val file = File(dir, name)
            if (!file.exists() || file.length() != bytes.size.toLong()) file.writeBytes(bytes)
            dir.listFiles { entry -> entry.name.startsWith(prefix) && entry.name != name }
                ?.forEach { old -> runCatching { old.delete() } }
            Uri.fromFile(file).toString()
        }.getOrNull()
    }

    private fun removeCachedArtwork(uri: Uri) {
        runCatching {
            val prefix = "${uri.toString().hashCode()}-"
            artworkDir().listFiles { entry -> entry.name.startsWith(prefix) }
                ?.forEach { old -> old.delete() }
        }
    }

    /** App storage, not the cache: Android clears the cache folder and would take the covers with it. */
    private fun artworkDir(): File = File(context.filesDir, "local-artwork").apply { mkdirs() }

    private fun labelFor(treeUri: String): String {
        directDirectory(treeUri)?.let { directory ->
            return directory.name.takeIf { it.isNotBlank() }
                ?: directory.parentFile?.name
                ?: directory.path
        }
        val uri = runCatching { Uri.parse(treeUri) }.getOrNull() ?: return treeUri
        val documentId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull()
        val tail = documentId?.substringAfterLast(':')?.takeIf { it.isNotBlank() }
            ?: documentId?.substringAfterLast('/')?.takeIf { it.isNotBlank() }
        return if (tail.isNullOrBlank()) "Device folder" else tail
    }

    /** A stored folder that is a plain filesystem path rather than a SAF tree. */
    private fun directDirectory(folder: String): File? {
        val file = when {
            folder.startsWith("file://") -> runCatching { File(java.net.URI(folder)) }.getOrNull()
            folder.startsWith("/") -> File(folder)
            else -> null
        } ?: return null
        return file.takeIf { it.isDirectory }
    }

    /**
     * `/Music/SpotifFlac` means the folder under primary external storage; a full path or a
     * `file://` URI is taken literally. Returns the directory only if it exists, so adding a
     * typo never creates a phantom entry in the list.
     */
    private fun resolveDirectory(rawPath: String): File? {
        val trimmed = rawPath.trim()
        if (trimmed.isEmpty()) return null
        val candidate = when {
            trimmed.startsWith("file://") -> runCatching { File(java.net.URI(trimmed)) }.getOrNull()
            trimmed.startsWith("/storage/") || trimmed.startsWith("/sdcard/") -> File(trimmed)
            trimmed.startsWith("/") -> File(primaryMusicRoot(), trimmed.removePrefix("/"))
            else -> File(primaryMusicRoot(), trimmed)
        } ?: return null
        return candidate.takeIf { it.isDirectory }
    }

    @Suppress("DEPRECATION")
    private fun primaryMusicRoot(): File = Environment.getExternalStorageDirectory()

    /**
     * Adds the music folder this build was asked to carry by default (`/Music/SpotifFlac`)
     * the first time it exists, even when other folders are already granted. Guarded by a
     * one-shot preference so removing it stays removed.
     */
    private suspend fun seedDefaultFolderOnce() {
        val prefs = context.getSharedPreferences(LOCAL_PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_DEFAULT_PATH_SEEDED, false)) return
        val directory = resolveDirectory(DEFAULT_FOLDER_PATH) ?: return
        prefs.edit().putBoolean(KEY_DEFAULT_PATH_SEEDED, true).apply()
        val value = directory.toURI().toString()
        val current = settings.settings.first().localFolders
        if (value !in current) {
            settings.update { it.copy(localFolders = current + value) }
        }
    }

    fun trackByUri(uri: String): LocalTrack? =
        _state.value.tracks.firstOrNull { it.uri == uri }

    /** Reads the persisted grants without triggering a scan. */
    suspend fun refreshFolders() {
        val folders = settings.settings.first().localFolders
        _state.update { it.copy(folders = folders.map { uri -> LocalFolder(uri, labelFor(uri)) }) }
    }

    private companion object {
        const val LOCAL_PREFS = "local_library"
        const val KEY_DEFAULT_PATH_SEEDED = "default_path_seeded"
        const val DEFAULT_FOLDER_PATH = "/Music/SpotifFlac"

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

        /** Names that usually mark a folder's cover image, matched case-insensitively. */
        val COVER_NAMES = setOf("cover", "folder", "front", "album", "albumart", "artwork")
        val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")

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
