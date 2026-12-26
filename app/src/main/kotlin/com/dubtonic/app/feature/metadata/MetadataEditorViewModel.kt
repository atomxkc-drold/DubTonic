package com.dubtonic.app.feature.metadata

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.dubtonic.app.data.local.CoverArtEdit
import com.dubtonic.app.data.local.CoverArtPictures
import com.dubtonic.app.data.local.LocalMetadataEditor
import com.dubtonic.app.data.local.TrackMetadata
import com.dubtonic.app.data.metadata.MetadataCandidate
import com.dubtonic.app.data.metadata.MetadataLookupRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class MetadataEditorUiState(
    val uri: String = "",
    val extensionHint: String = "",
    val loading: Boolean = true,
    val saving: Boolean = false,
    val metadata: TrackMetadata = TrackMetadata(),
    val original: TrackMetadata = TrackMetadata(),
    val candidates: List<MetadataCandidate> = emptyList(),
    val searching: Boolean = false,
    val error: String? = null,
    val message: String? = null,
    val saved: Boolean = false,
    /** Pending replacement cover, embedded only when Save is pressed. */
    val coverBytes: ByteArray? = null,
    val coverMime: String? = null,
    val coverWidth: Int = 0,
    val coverHeight: Int = 0,
    val coverPreviewUri: String? = null,
    val removeCover: Boolean = false,
    val coverEdited: Boolean = false,
) {
    val dirty: Boolean get() = (metadata != original || coverEdited) && !loading
}

@HiltViewModel
class MetadataEditorViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val editor: LocalMetadataEditor,
    private val lookup: MetadataLookupRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(MetadataEditorUiState())
    val state: StateFlow<MetadataEditorUiState> = _state.asStateFlow()

    fun load(uri: String, extensionHint: String) {
        val existing = _state.value
        if (existing.uri == uri && !existing.loading && existing.error == null) return
        _state.value = MetadataEditorUiState(
            uri = uri,
            extensionHint = extensionHint,
            loading = true,
        )
        viewModelScope.launch {
            val result = editor.read(uri, extensionHint)
            result.fold(
                onSuccess = { loaded ->
                    _state.update {
                        it.copy(
                            loading = false,
                            metadata = loaded,
                            original = loaded,
                            error = null,
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            loading = false,
                            error = error.message ?: "Could not read the file's tags.",
                        )
                    }
                },
            )
        }
    }

    fun updateMetadata(transform: (TrackMetadata) -> TrackMetadata) {
        _state.update { current ->
            current.copy(
                metadata = transform(current.metadata),
                message = null,
                saved = false,
            )
        }
    }

    fun searchOnline() {
        val current = _state.value.metadata
        val query = listOf(current.title, current.artist)
            .filter { it.isNotBlank() }
            .joinToString(" ")
        if (query.isBlank()) {
            _state.update { it.copy(error = "Add a title or artist before searching online.") }
            return
        }
        if (_state.value.searching) return
        _state.update {
            it.copy(
                searching = true,
                error = null,
                message = null,
                candidates = emptyList(),
            )
        }
        viewModelScope.launch {
            val result = runCatching { lookup.search(query) }
            _state.update { state ->
                result.fold(
                    onSuccess = { candidates ->
                        state.copy(
                            searching = false,
                            candidates = candidates,
                            message = if (candidates.isEmpty()) {
                                "No online matches for \"$query\"."
                            } else {
                                "Tap a match to fill the fields."
                            },
                        )
                    },
                    onFailure = { error ->
                        state.copy(
                            searching = false,
                            error = error.message ?: "Online lookup failed.",
                        )
                    },
                )
            }
        }
    }

    fun applyCandidate(candidate: MetadataCandidate) {
        _state.update { state ->
            val current = state.metadata
            state.copy(
                metadata = current.copy(
                    title = candidate.title.ifBlank { current.title },
                    artist = candidate.artist.ifBlank { current.artist },
                    album = candidate.album.ifBlank { current.album },
                    albumArtist = candidate.albumArtist.ifBlank { current.albumArtist },
                    year = candidate.year.ifBlank { current.year },
                    genre = candidate.genre.ifBlank { current.genre },
                    track = candidate.track.ifBlank { current.track },
                    disc = candidate.disc.ifBlank { current.disc },
                ),
                candidates = emptyList(),
                message = "Filled from the online match. Review, then save.",
                error = null,
                saved = false,
            )
        }
        val artworkUrl = candidate.artworkUrl?.takeIf { it.isNotBlank() } ?: return
        viewModelScope.launch {
            val prepared = withContext(Dispatchers.IO) { downloadCover(artworkUrl) }
            prepared?.let { cover ->
                _state.update { state ->
                    // Do not clobber art the user picked while the download was in flight.
                    if (state.coverEdited) return@update state
                    state.copy(
                        coverBytes = cover.bytes,
                        coverMime = cover.mime,
                        coverWidth = cover.width,
                        coverHeight = cover.height,
                        coverPreviewUri = artworkUrl,
                        removeCover = false,
                        coverEdited = true,
                        message = "Filled from the online match, including album art. Review, then save.",
                    )
                }
            }
        }
    }

    /** Picked from the system photo picker; bytes stay pending until Save. */
    fun chooseCover(uri: Uri) {
        viewModelScope.launch {
            val prepared = withContext(Dispatchers.IO) { readPickedCover(uri) }
            prepared.fold(
                onSuccess = { cover ->
                    _state.update {
                        it.copy(
                            coverBytes = cover.bytes,
                            coverMime = cover.mime,
                            coverWidth = cover.width,
                            coverHeight = cover.height,
                            coverPreviewUri = uri.toString(),
                            removeCover = false,
                            coverEdited = true,
                            error = null,
                            message = "New album art selected. Save to embed it.",
                            saved = false,
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(error = error.message ?: "Could not read that image.")
                    }
                },
            )
        }
    }

    fun removeCover() {
        _state.update {
            it.copy(
                coverBytes = null,
                coverMime = null,
                coverWidth = 0,
                coverHeight = 0,
                coverPreviewUri = null,
                removeCover = true,
                coverEdited = true,
                error = null,
                message = "Album art will be removed when you save.",
                saved = false,
            )
        }
    }

    fun save() {
        val snapshot = _state.value
        if (snapshot.loading || snapshot.saving || !snapshot.dirty) return
        if (snapshot.metadata.title.isBlank()) {
            _state.update { it.copy(error = "Title cannot be empty.") }
            return
        }
        _state.update { it.copy(saving = true, error = null, message = null) }
        val coverEdit = when {
            snapshot.removeCover -> CoverArtEdit(remove = true)
            snapshot.coverBytes != null -> CoverArtEdit(
                bytes = snapshot.coverBytes,
                mimeType = snapshot.coverMime ?: "image/jpeg",
                width = snapshot.coverWidth,
                height = snapshot.coverHeight,
            )
            else -> null
        }
        viewModelScope.launch {
            val result = editor.save(
                uri = snapshot.uri,
                extensionHint = extensionFromCodec(snapshot.uri, snapshot.extensionHint),
                metadata = snapshot.metadata,
                cover = coverEdit,
            )
            result.fold(
                onSuccess = {
                    _state.update {
                        it.copy(
                            saving = false,
                            original = it.metadata,
                            saved = true,
                            coverEdited = false,
                            message = if (coverEdit != null) {
                                "Tags and album art saved to the file."
                            } else {
                                "Tags saved to the file."
                            },
                            error = null,
                        )
                    }
                },
                onFailure = { error ->
                    _state.update {
                        it.copy(
                            saving = false,
                            error = error.message ?: "Could not save the tags.",
                        )
                    }
                },
            )
        }
    }

    private data class PreparedCover(
        val bytes: ByteArray,
        val mime: String,
        val width: Int,
        val height: Int,
    )

    private fun readPickedCover(uri: Uri): Result<PreparedCover> = runCatching {
        val raw = context.contentResolver.openInputStream(uri)?.use { stream ->
            readLimited(stream)
        } ?: error("Could not open that image.")
        val fallbackMime = context.contentResolver.getType(uri)
        prepareCoverBytes(raw, fallbackMime)
    }

    private fun downloadCover(url: String): PreparedCover? = runCatching {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty(
                "User-Agent",
                "DubTonic/1.6.0 ( https://github.com/atomxkc-drold/DubTonic )",
            )
        }
        try {
            if (connection.responseCode !in 200..299) return@runCatching null
            val raw = connection.inputStream.use { readLimited(it) }
            prepareCoverBytes(raw, connection.contentType)
        } finally {
            connection.disconnect()
        }
    }.getOrNull()

    private fun readLimited(stream: java.io.InputStream): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            out.write(buffer, 0, read)
            if (out.size() > MAX_COVER_BYTES) error("That image is too large (max 8 MB).")
        }
        return out.toByteArray()
    }

    /**
     * Keeps JPEG/PNG/WebP as-is when they are already a reasonable size; anything else
     * (GIF, HEIC, BMP, oversized art) is decoded and re-encoded as a smaller JPEG so the
     * tag stays compatible with every player.
     */
    private fun prepareCoverBytes(raw: ByteArray, fallbackMime: String?): PreparedCover {
        if (raw.isEmpty()) error("That image is empty.")
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(raw, 0, raw.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            error("That file is not a readable image.")
        }
        val sniffed = CoverArtPictures.mimeTypeFor(raw)
            ?: fallbackMime?.substringBefore(';')?.trim()?.takeIf { it.startsWith("image/") }
        if ((sniffed == "image/jpeg" || sniffed == "image/png" || sniffed == "image/webp") &&
            maxOf(bounds.outWidth, bounds.outHeight) <= MAX_COVER_DIMENSION
        ) {
            return PreparedCover(raw, sniffed!!, bounds.outWidth, bounds.outHeight)
        }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_COVER_DIMENSION) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeByteArray(raw, 0, raw.size, options)
            ?: error("That image could not be decoded.")
        val largest = maxOf(decoded.width, decoded.height)
        val scaled = if (largest > MAX_COVER_DIMENSION) {
            val ratio = MAX_COVER_DIMENSION.toFloat() / largest
            Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * ratio).toInt().coerceAtLeast(1),
                (decoded.height * ratio).toInt().coerceAtLeast(1),
                true,
            )
        } else {
            decoded
        }
        val outWidth = scaled.width
        val outHeight = scaled.height
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 90, out)
        if (scaled !== decoded) scaled.recycle()
        decoded.recycle()
        return PreparedCover(out.toByteArray(), "image/jpeg", outWidth, outHeight)
    }

    private fun extensionFromCodec(uri: String, codecHint: String): String {
        val fromUri = uri.substringBefore('?').substringAfterLast('.', "")
        val candidate = fromUri.lowercase().takeIf { it.length in 2..5 }
        return candidate ?: codecHint.lowercase()
    }

    private companion object {
        const val MAX_COVER_BYTES = 8 * 1024 * 1024
        const val MAX_COVER_DIMENSION = 1600
    }
}
