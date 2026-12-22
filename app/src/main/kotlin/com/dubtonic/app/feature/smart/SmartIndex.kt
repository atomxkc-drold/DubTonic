package com.dubtonic.app.feature.smart

import android.content.Context
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.domain.repository.MusicRepository
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.text.textembedder.TextEmbedder
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.ByteBuffer
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** One indexed track: its id, the metadata hash it was built from, and its embedding. */
data class SmartEntry(
    val trackId: String,
    val textHash: Int,
    val vector: FloatArray,
)

data class SmartHit(val trackId: String, val score: Float)

data class SmartStatus(
    val modelReady: Boolean = false,
    val downloading: Boolean = false,
    val downloadProgress: Float = 0f,
    val indexing: Boolean = false,
    val indexed: Int = 0,
    val total: Int = 0,
    val error: String? = null,
) {
    val ready: Boolean get() = modelReady && indexed > 0
}

/** The moods Smart Library can sort the collection into without any audio analysis. */
data class SmartMood(val label: String, val prompt: String)

/**
 * Local semantic index over the library.
 *
 * Track rows are embedded from their own metadata (title, artist, album, genre, format) with
 * a 6 MB on-device sentence encoder. Search, moods and "more like this" are cosine lookups
 * over the same vectors, so they all work offline and never upload a query.
 */
@Singleton
class SmartIndex @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicRepository: MusicRepository,
    private val modelStore: SmartModelStore,
) {

    private val _status = MutableStateFlow(
        SmartStatus(modelReady = modelStore.isReady())
    )
    val status: StateFlow<SmartStatus> = _status.asStateFlow()

    private val embedderLock = Mutex()
    private val dataLock = Mutex()
    private var embedder: TextEmbedder? = null
    private var modelBuffer: ByteBuffer? = null
    private var entries: List<SmartEntry> = emptyList()
    private val moodVectors = mutableMapOf<String, FloatArray>()
    private var loaded = false

    val moods: List<SmartMood> = listOf(
        SmartMood("Calm", "calm quiet ambient acoustic sleep soft"),
        SmartMood("Focus", "focus instrumental study concentration minimal techno"),
        SmartMood("Workout", "workout high energy dance fast driving electronic"),
        SmartMood("Late night", "late night slow moody after hours jazz r&b"),
        SmartMood("Happy", "happy upbeat bright sunny pop feel good"),
        SmartMood("Melancholy", "melancholy sad rainy emotional ballad"),
    )

    /** Downloads the encoder and builds the index in one flow; returns an error or null. */
    suspend fun enable(onProgress: (SmartStatus) -> Unit = {}): String? {
        if (!modelStore.isReady()) {
            _status.update { it.copy(downloading = true, error = null, downloadProgress = 0f) }
            val problem = modelStore.download { fraction ->
                _status.update { it.copy(downloadProgress = fraction) }
                onProgress(_status.value)
            }
            _status.update { it.copy(downloading = false, modelReady = problem == null) }
            if (problem != null) {
                _status.update { it.copy(error = problem) }
                return problem
            }
        }
        resetEmbedder()
        return build(force = true, onProgress = onProgress)
    }

    suspend fun rebuild(onProgress: (SmartStatus) -> Unit = {}): String? = build(true, onProgress)

    suspend fun remove(): Unit {
        resetEmbedder()
        dataLock.withLock {
            entries = emptyList()
            moodVectors.clear()
            loaded = false
        }
        modelStore.deleteAll()
        _status.value = SmartStatus()
    }

    private suspend fun build(force: Boolean, onProgress: (SmartStatus) -> Unit): String? =
        withContext(Dispatchers.Default) {
            if (!modelStore.isReady()) {
                _status.update { it.copy(error = "The model is not downloaded") }
                return@withContext "The model is not downloaded"
            }
            if (!force && loadIndex()) return@withContext null

            val tracks = runCatching { musicRepository.tracksSnapshot() }.getOrDefault(emptyList())
            if (tracks.isEmpty()) {
                _status.update { it.copy(indexing = false, indexed = 0, total = 0) }
                return@withContext null
            }
            _status.update {
                it.copy(
                    indexing = true,
                    indexed = 0,
                    total = tracks.size,
                    error = null,
                    modelReady = true,
                )
            }
            val embedded = ArrayList<SmartEntry>(tracks.size)
            var lastReport = 0L
            tracks.forEachIndexed { index, track ->
                val text = textFor(track)
                if (text.isNotBlank()) {
                    val vector = embed(text)
                    if (vector != null && vector.isNotEmpty()) {
                        embedded += SmartEntry(track.id, text.hashCode(), vector)
                    }
                }
                val now = System.currentTimeMillis()
                if (now - lastReport > 120 || index == tracks.lastIndex) {
                    lastReport = now
                    _status.update { it.copy(indexed = embedded.size) }
                    onProgress(_status.value)
                }
            }
            dataLock.withLock {
                entries = embedded
                moodVectors.clear()
                loaded = true
            }
            saveIndex(embedded)
            _status.update {
                it.copy(indexing = false, indexed = embedded.size, total = tracks.size)
            }
            null
        }

    suspend fun search(query: String, limit: Int = 40): List<SmartHit> =
        withContext(Dispatchers.Default) {
            val text = query.trim()
            if (text.length < 2) return@withContext emptyList()
            ensureLoaded()
            val vector = embed(text) ?: return@withContext emptyList()
            rank(vector, limit)
        }

    suspend fun mood(label: String, limit: Int = 40): List<SmartHit> =
        withContext(Dispatchers.Default) {
            ensureLoaded()
            val mood = moods.firstOrNull { it.label == label } ?: return@withContext emptyList()
            val vector = embedderLock.withLock {
                moodVectors.getOrPut(mood.label) { embedLocked(mood.prompt) ?: FloatArray(0) }
            }
            if (vector.isEmpty()) return@withContext emptyList()
            rank(vector, limit)
        }

    suspend fun moreLike(trackId: String, limit: Int = 40): List<SmartHit> =
        withContext(Dispatchers.Default) {
            ensureLoaded()
            val source = dataLock.withLock { entries.firstOrNull { it.trackId == trackId } }
                ?: return@withContext emptyList()
            rank(source.vector, limit, exclude = trackId)
        }

    suspend fun tracks(): List<Track> =
        withContext(Dispatchers.IO) {
            runCatching { musicRepository.tracksSnapshot() }.getOrDefault(emptyList())
        }

    private fun rank(vector: FloatArray, limit: Int, exclude: String? = null): List<SmartHit> {
        val snapshot = entries
        return snapshot.asSequence()
            .filter { it.trackId != exclude && it.vector.size == vector.size }
            .map { SmartHit(it.trackId, dot(vector, it.vector)) }
            .sortedByDescending { it.score }
            .take(limit)
            .toList()
    }

    private suspend fun ensureLoaded() {
        if (!loaded) loadIndex()
        if (entries.isEmpty() && !_status.value.indexing && modelStore.isReady()) {
            // First visit after an update: build quietly in the background of the query.
            build(force = true) {}
        }
    }

    private suspend fun loadIndex(): Boolean = withContext(Dispatchers.IO) {
        dataLock.withLock {
            if (loaded) return@withLock true
            val file = modelStore.indexPath()
            if (!file.exists()) return@withLock false
            runCatching {
                DataInputStream(file.inputStream().buffered()).use { input ->
                    if (input.readInt() != MAGIC) return@use false
                    if (input.readInt() != VERSION) return@use false
                    val dimension = input.readInt()
                    val count = input.readInt()
                    if (dimension !in 8..2048 || count < 0 || count > 1_000_000) return@use false
                    val loadedEntries = ArrayList<SmartEntry>(count)
                    repeat(count) {
                        val id = input.readUTF()
                        val hash = input.readInt()
                        val vector = FloatArray(dimension) { input.readFloat() }
                        loadedEntries += SmartEntry(id, hash, vector)
                    }
                    entries = loadedEntries
                    loaded = true
                    true
                }
            }.getOrDefault(false).also { ok ->
                if (ok) {
                    _status.update {
                        it.copy(modelReady = true, indexed = entries.size, total = entries.size)
                    }
                }
            }
        }
    }

    private suspend fun saveIndex(list: List<SmartEntry>) = withContext(Dispatchers.IO) {
        val file = modelStore.indexPath()
        val temp = File(file.parentFile, "${file.name}.part")
        runCatching {
            val dimension = list.firstOrNull()?.vector?.size ?: 0
            DataOutputStream(temp.outputStream().buffered()).use { output ->
                output.writeInt(MAGIC)
                output.writeInt(VERSION)
                output.writeInt(dimension)
                output.writeInt(list.size)
                list.forEach { entry ->
                    output.writeUTF(entry.trackId)
                    output.writeInt(entry.textHash)
                    entry.vector.forEach(output::writeFloat)
                }
            }
            if (file.exists()) file.delete()
            if (!temp.renameTo(file)) {
                temp.delete()
                _status.update { it.copy(error = "Could not save the index") }
            }
        }.onFailure { error ->
            temp.delete()
            _status.update { it.copy(error = error.message ?: "Could not save the index") }
        }
    }

    private fun textFor(track: Track): String = buildString {
        append(track.title)
        append(' ')
        append(track.artist)
        append(' ')
        append(track.album)
        track.genre?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
        track.format?.takeIf { it.isNotBlank() }?.let { append(' ').append(it) }
        track.year?.let { append(' ').append(it) }
    }.trim().take(240)

    private suspend fun embed(text: String): FloatArray? = embedderLock.withLock {
        embedLocked(text)
    }

    private fun embedLocked(text: String): FloatArray? = runCatching {
        val engine = ensureEmbedderLocked() ?: return null
        val result = engine.embed(text)
        result.embeddingResult().embeddings().firstOrNull()
            ?.let { it.floatEmbedding()?.takeIf { vector -> vector.isNotEmpty() } }
    }.getOrNull()

    private fun ensureEmbedderLocked(): TextEmbedder? {
        embedder?.let { return it }
        val file = modelStore.modelFile()
        if (!modelStore.isReady()) return null
        return runCatching {
            val bytes = file.readBytes()
            val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
                put(bytes)
                rewind()
            }
            val options = TextEmbedder.TextEmbedderOptions.builder()
                .setBaseOptions(BaseOptions.builder().setModelAssetBuffer(buffer).build())
                .setL2Normalize(true)
                .build()
            TextEmbedder.createFromOptions(context, options).also {
                embedder = it
                modelBuffer = buffer
            }
        }.getOrElse { error ->
            _status.update { it.copy(error = error.message ?: "Could not load the model") }
            null
        }
    }

    private fun resetEmbedder() {
        runCatching { embedder?.close() }
        embedder = null
        modelBuffer = null
        moodVectors.clear()
    }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }

    private companion object {
        const val MAGIC = 0x44544F4E
        const val VERSION = 1
    }
}
