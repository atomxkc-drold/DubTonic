package com.dubtonic.app.feature.player

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.Uri
import android.os.SystemClock
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.PlaybackSource
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.playback.PatchedYtMusic
import com.dubtonic.app.playback.PatchedYtMusicSessionService
import com.dubtonic.app.playback.PlaybackService
import androidx.media3.session.SessionToken
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** One resolved entry in the playback queue, enough to draw an Up Next row. */
data class PlaybackQueueItem(
    val mediaId: String,
    val title: String,
    val artist: String,
    val artworkUri: Uri?,
    val durationMs: Long,
    val source: PlaybackSource = PlaybackSource.SUBSONIC,
)

data class PlaybackUiState(
    val isConnected: Boolean = false,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUri: Uri? = null,
    val trackId: String = "",
    /** True when the bytes currently playing come from a local file/download. */
    val isLocalSource: Boolean = false,
    /** Source-coded identity for the playing glyph: local file, Subsonic stream or YT Music. */
    val source: PlaybackSource? = null,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val hasQueue: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    /** Snapshot of the session queue, newest first, for the Up Next sheet. */
    val queue: List<PlaybackQueueItem> = emptyList(),
    val currentIndex: Int = -1,
) {
    val progress: Float
        get() = if (durationMs > 0) {
            (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
}

/**
 * The source the glyph should paint. A downloaded/local file always reads blue even if the
 * media item's source tag still names the server it came from.
 */
val PlaybackUiState.effectiveSource: PlaybackSource?
    get() = if (isLocalSource) PlaybackSource.LOCAL else source

/** Details captured at handoff so the UI has something to show before the patched app
 *  publishes its own MediaSession metadata. */
private data class PatchedHandoff(
    val videoId: String,
    val title: String,
    val artist: String,
    val album: String,
    val artworkUri: Uri?,
    val durationMs: Long,
)

/**
 * Single UI-side handle on the MediaSession. UI never touches ExoPlayer directly.
 */
@Singleton
class PlaybackConnection @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /**
     * Playback position on its own flow. The progress ticker must not republish the whole
     * [PlaybackUiState] twice a second: every screen that collects the state would recompose
     * just to move a two-pixel bar. Only the bar listens here.
     */
    private val _positionMs = MutableStateFlow(0L)
    val positionMs: StateFlow<Long> = _positionMs.asStateFlow()

    private var cachedQueue: List<PlaybackQueueItem> = emptyList()
    /** Artwork resolved after a MediaItem was queued, keyed by media id. */
    private val artworkOverrides = java.util.concurrent.ConcurrentHashMap<String, Uri>()
    private var controller: MediaController? = null
    private var connecting = false
    private var progressJob: Job? = null

    // --- Patched YouTube Music engine bridge -------------------------------------------
    private val sessionManager: MediaSessionManager? =
        context.getSystemService(MediaSessionManager::class.java)
    private val listenerComponent = ComponentName(context, PatchedYtMusicSessionService::class.java)
    private var externalWatcher = false
    private var externalMode = false
    private var externalController: android.media.session.MediaController? = null
    private var externalHandoff: PatchedHandoff? = null
    private var externalArtCache: Pair<Int, Uri>? = null

    private val externalSessionsListener =
        MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
            syncExternalController(controllers.orEmpty())
        }

    private val externalCallback = object : android.media.session.MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) {
            externalController?.let(::publishExternal)
        }

        override fun onMetadataChanged(metadata: MediaMetadata?) {
            externalController?.let(::publishExternal)
        }

        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) {
            externalController?.let(::publishExternal)
        }

        override fun onSessionDestroyed() {
            externalController = null
            if (externalMode) {
                progressJob?.cancel()
                _state.update { it.copy(isPlaying = false, isBuffering = false) }
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
            if (externalMode) {
                progressJob?.cancel()
                return
            }
            publish(player, timelineChanged = events.contains(Player.EVENT_TIMELINE_CHANGED))
        }
    }

    fun connect() {
        if (controller != null || connecting) return
        connecting = true

        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        future.addListener(
            {
                try {
                    val mediaController = future.get()
                    controller = mediaController
                    mediaController.addListener(listener)
                    if (!externalMode) publish(mediaController)
                } finally {
                    connecting = false
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    private fun ensureExternalWatcher() {
        if (externalWatcher) return
        if (!PatchedYtMusic.hasSessionAccess(context)) return
        val manager = sessionManager ?: return
        runCatching {
            manager.addOnActiveSessionsChangedListener(externalSessionsListener, listenerComponent)
            externalWatcher = true
            syncExternalController(manager.getActiveSessions(listenerComponent))
        }.onFailure {
            externalWatcher = false
        }
    }

    private fun syncExternalController(controllers: List<android.media.session.MediaController>) {
        val patched = controllers.firstOrNull { it.packageName in PatchedYtMusic.PACKAGES }
        if (patched == null) {
            if (externalMode && externalController != null) {
                // The patched session disappeared (app closed/force-stopped).
                externalController = null
                progressJob?.cancel()
                _state.update { it.copy(isPlaying = false, isBuffering = false) }
            }
            return
        }
        if (externalController?.sessionToken != patched.sessionToken) {
            runCatching { externalController?.unregisterCallback(externalCallback) }
            externalController = patched
            runCatching { patched.registerCallback(externalCallback) }
        }
        val enabled = settingsRepository.settings.value.youtube.usePatchedEngine
        val playing = patched.playbackState?.state == PlaybackState.STATE_PLAYING
        if (!externalMode && enabled && playing && patched.metadata != null) {
            // The user started the patched app directly; mirror it in DubTonic too.
            externalMode = true
            externalHandoff = null
            controller?.let { if (it.isPlaying) it.pause() }
            publishExternal(patched)
        } else if (externalMode) {
            publishExternal(patched)
        }
    }

    private fun shouldHandoff(item: MediaItem): Boolean {
        // Native DubTonic engine only: never hand YouTube Music off to an external app.
        return false
    }

    private fun handOff(item: MediaItem, startPositionMs: Long = 0L): Boolean {
        val videoId = AudioSourceType.youtubeVideoId(item.mediaId) ?: return false
        val pkg = PatchedYtMusic.installedPackage(context) ?: return false
        ensureExternalWatcher()
        controller?.let { internal ->
            if (internal.isPlaying) internal.pause()
        }
        val metadata = item.mediaMetadata
        val handoff = PatchedHandoff(
            videoId = videoId,
            title = metadata.title?.toString().orEmpty(),
            artist = metadata.artist?.toString().orEmpty(),
            album = metadata.albumTitle?.toString().orEmpty(),
            artworkUri = metadata.artworkUri,
            durationMs = (metadata.durationMs ?: 0L).coerceAtLeast(0L),
        )
        externalHandoff = handoff
        externalMode = true
        externalArtCache = null
        progressJob?.cancel()
        val launched = PatchedYtMusic.play(context, videoId, pkg)
        if (!launched) {
            externalMode = false
            externalHandoff = null
            return false
        }
        _positionMs.value = startPositionMs.coerceAtLeast(0L)
        publishExternalState(
            title = handoff.title,
            artist = handoff.artist,
            album = handoff.album,
            artworkUri = handoff.artworkUri,
            trackId = item.mediaId,
            durationMs = handoff.durationMs,
            positionMs = startPositionMs.coerceAtLeast(0L),
            isPlaying = true,
            isBuffering = false,
            queue = emptyList(),
            currentIndex = -1,
        )
        return true
    }

    private fun leaveExternalMode(stopExternal: Boolean) {
        if (!externalMode) return
        externalMode = false
        externalHandoff = null
        progressJob?.cancel()
        val external = externalController
        if (stopExternal && external != null) {
            runCatching { external.transportControls.stop() }
        }
        runCatching { external?.unregisterCallback(externalCallback) }
        externalController = null
        controller?.let(::publish)
    }

    /**
     * Swaps the artwork shown for [trackId] without touching the playback queue itself.
     * Used when a YouTube row's release cover resolves after playback has already started,
     * so Now Playing, the mini player and queue rows update immediately instead of keeping
     * the video thumbnail until the song is queued again.
     */
    fun updateArtwork(trackId: String, artworkUri: Uri?) {
        if (trackId.isBlank() || artworkUri == null) return
        if (artworkOverrides.put(trackId, artworkUri) == artworkUri) return
        val queueChanged = cachedQueue.any { it.mediaId == trackId && it.artworkUri != artworkUri }
        if (queueChanged) {
            cachedQueue = cachedQueue.map {
                if (it.mediaId == trackId) it.copy(artworkUri = artworkUri) else it
            }
        }
        if (externalMode) {
            val handoff = externalHandoff
            if (handoff != null && AudioSourceType.YT_ID_PREFIX + handoff.videoId == trackId) {
                externalHandoff = handoff.copy(artworkUri = artworkUri)
            }
        }
        _state.update { state ->
            val isCurrent = state.trackId == trackId
            if (!isCurrent && !queueChanged) return@update state
            state.copy(
                artworkUri = if (isCurrent) artworkUri else state.artworkUri,
                queue = if (queueChanged) cachedQueue else state.queue,
            )
        }
    }

    private fun publishExternal(controller: android.media.session.MediaController) {
        if (!externalMode) return
        val metadata = controller.metadata
        val state = controller.playbackState
        val handoff = externalHandoff
        val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() } ?: handoff?.title.orEmpty()
        val artist = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() }
            ?: metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.takeIf { it.isNotBlank() }
            ?: handoff?.artist.orEmpty()
        val album = metadata?.getString(MediaMetadata.METADATA_KEY_ALBUM)
            ?.takeIf { it.isNotBlank() } ?: handoff?.album.orEmpty()
        val rawId = metadata?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
            ?.takeIf { it.isNotBlank() } ?: handoff?.videoId
        val trackId = when {
            rawId == null -> ""
            AudioSourceType.isYoutubeId(rawId) -> rawId
            else -> AudioSourceType.YT_ID_PREFIX + rawId
        }
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
            ?.takeIf { it > 0L } ?: handoff?.durationMs ?: 0L
        val playing = state?.state == PlaybackState.STATE_PLAYING
        val buffering = state?.state == PlaybackState.STATE_BUFFERING
        val position = externalPosition(state)
        val externalQueue = controller.queue.orEmpty()
        val queue = externalQueue.map { entry ->
            val description = entry.description
            PlaybackQueueItem(
                mediaId = entry.queueId.toString(),
                title = description?.title?.toString().orEmpty(),
                artist = description?.subtitle?.toString().orEmpty(),
                artworkUri = null,
                durationMs = 0L,
                source = PlaybackSource.YT_MUSIC,
            )
        }
        publishExternalState(
            title = title,
            artist = artist,
            album = album,
            artworkUri = externalArtworkUri(metadata) ?: handoff?.artworkUri,
            trackId = trackId,
            durationMs = duration,
            positionMs = position,
            isPlaying = playing,
            isBuffering = buffering,
            queue = queue,
            currentIndex = -1,
        )
        startExternalProgress(controller, duration, trackId)
    }

    private fun publishExternalState(
        title: String,
        artist: String,
        album: String,
        artworkUri: Uri?,
        trackId: String,
        durationMs: Long,
        positionMs: Long,
        isPlaying: Boolean,
        isBuffering: Boolean,
        queue: List<PlaybackQueueItem>,
        currentIndex: Int,
    ) {
        _positionMs.value = positionMs
        _state.value = PlaybackUiState(
            isConnected = true,
            title = title,
            artist = artist,
            album = album,
            artworkUri = artworkUri,
            trackId = trackId,
            isLocalSource = false,
            source = PlaybackSource.YT_MUSIC,
            isPlaying = isPlaying,
            isBuffering = isBuffering,
            hasQueue = queue.isNotEmpty(),
            positionMs = positionMs,
            durationMs = durationMs,
            shuffleEnabled = false,
            repeatMode = Player.REPEAT_MODE_OFF,
            queue = queue,
            currentIndex = currentIndex,
        )
    }

    private fun externalPosition(state: PlaybackState?): Long {
        if (state == null) return 0L
        val elapsed = if (state.state == PlaybackState.STATE_PLAYING) {
            (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
        } else {
            0L
        }
        return (state.position + (elapsed * state.playbackSpeed).toLong()).coerceAtLeast(0L)
    }

    private fun startExternalProgress(
        controller: android.media.session.MediaController,
        durationMs: Long,
        trackId: String,
    ) {
        progressJob?.cancel()
        val state = controller.playbackState
        if (state?.state != PlaybackState.STATE_PLAYING) return
        progressJob = scope.launch {
            while (isActive && externalMode) {
                delay(500)
                val current = controller.playbackState ?: break
                if (current.state == PlaybackState.STATE_PLAYING) {
                    val position = externalPosition(current)
                    _positionMs.value = if (durationMs > 0L) {
                        position.coerceAtMost(durationMs)
                    } else {
                        position
                    }
                }
            }
        }
    }

    private fun externalArtworkUri(metadata: MediaMetadata?): Uri? {
        if (metadata == null) return null
        val direct = metadata.getString(MediaMetadata.METADATA_KEY_ART_URI)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_ALBUM_ART_URI)
        if (!direct.isNullOrBlank()) return Uri.parse(direct)
        return runCatching {
            val bitmap = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
                ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                ?: return null
            val key = bitmap.hashCode()
            externalArtCache?.let { (cachedKey, uri) ->
                if (cachedKey == key) return uri
            }
            val file = File(context.cacheDir, "patched_yt_art_$key.png")
            if (!file.exists()) {
                FileOutputStream(file).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
                }
            }
            val uri = Uri.fromFile(file)
            externalArtCache = key to uri
            uri
        }.getOrNull()
    }

    fun play(items: List<MediaItem>, startIndex: Int = 0) {
        if (items.isEmpty()) return
        val start = startIndex.coerceIn(0, items.lastIndex)
        val item = items[start]
        if (shouldHandoff(item) && handOff(item)) return
        leaveExternalMode(stopExternal = true)
        val controller = controller ?: return
        controller.shuffleModeEnabled = false
        controller.setMediaItems(items, start, 0L)
        controller.prepare()
        controller.play()
    }

    fun playShuffled(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val shuffled = items.shuffled()
        if (shouldHandoff(shuffled.first()) && handOff(shuffled.first())) return
        leaveExternalMode(stopExternal = true)
        val controller = controller ?: return
        controller.shuffleModeEnabled = true
        controller.setMediaItems(shuffled, 0, 0L)
        controller.prepare()
        controller.play()
    }

    fun togglePlayPause() {
        if (externalMode) {
            val external = externalController
            if (external != null) {
                if (external.playbackState?.state == PlaybackState.STATE_PLAYING) {
                    external.transportControls.pause()
                } else {
                    external.transportControls.play()
                }
            } else {
                _state.update { it.copy(isPlaying = !it.isPlaying) }
            }
            return
        }
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun next() {
        if (externalMode) {
            externalController?.transportControls?.skipToNext()
            return
        }
        controller?.seekToNextMediaItem()
    }

    /** Stops playback and clears the queue, used by the mini player's swipe-down. */
    fun dismiss() {
        if (externalMode) {
            externalMode = false
            externalHandoff = null
            progressJob?.cancel()
            val external = externalController
            runCatching { external?.transportControls?.stop() }
            runCatching { external?.unregisterCallback(externalCallback) }
            externalController = null
            _positionMs.value = 0L
            _state.value = PlaybackUiState(isConnected = controller != null)
            return
        }
        val controller = controller ?: return
        runCatching {
            controller.stop()
            controller.clearMediaItems()
        }
    }

    /** Restarts the current song; tapping again within the intro steps to the previous one. */
    fun previous() {
        if (externalMode) {
            externalController?.transportControls?.skipToPrevious()
            return
        }
        controller?.seekToPrevious()
    }

    /** Insert right after the playing item, or start the session when nothing is queued. */
    fun playNext(items: List<MediaItem>) {
        if (externalMode) return
        val controller = controller ?: return
        if (items.isEmpty()) return
        if (controller.mediaItemCount == 0) {
            controller.setMediaItems(items, 0, 0L)
            controller.prepare()
            controller.play()
        } else {
            val index = (controller.currentMediaItemIndex + 1)
                .coerceIn(0, controller.mediaItemCount)
            controller.addMediaItems(index, items)
        }
        publish(controller)
    }

    /** Append to the end; an idle session starts playing the first queued item. */
    fun addToQueue(items: List<MediaItem>) {
        if (externalMode) return
        val controller = controller ?: return
        if (items.isEmpty()) return
        val wasEmpty = controller.mediaItemCount == 0
        controller.addMediaItems(controller.mediaItemCount, items)
        if (wasEmpty) {
            controller.prepare()
            controller.play()
        }
        publish(controller)
    }

    fun playQueueItem(index: Int) {
        if (externalMode) {
            val queue = externalController?.queue.orEmpty()
            if (index in queue.indices) {
                externalController?.transportControls?.skipToQueueItem(queue[index].queueId)
            }
            return
        }
        val controller = controller ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.seekToDefaultPosition(index)
        controller.play()
        publish(controller)
    }

    fun removeQueueItem(index: Int) {
        if (externalMode) return
        val controller = controller ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.removeMediaItem(index)
        publish(controller)
    }

    fun seekTo(positionMs: Long) {
        if (externalMode) {
            val target = positionMs.coerceAtLeast(0L)
            externalController?.transportControls?.seekTo(target)
            _positionMs.value = target
            _state.update { it.copy(positionMs = target) }
            return
        }
        controller?.seekTo(positionMs)
        controller?.let(::publish)
    }

    fun setShuffle(enabled: Boolean) {
        if (externalMode) {
            _state.update { it.copy(shuffleEnabled = enabled) }
            return
        }
        controller?.shuffleModeEnabled = enabled
    }

    fun cycleRepeatMode() {
        if (externalMode) return
        val controller = controller ?: return
        controller.repeatMode = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
    }

    private fun publish(player: Player, timelineChanged: Boolean = true) {
        val metadata = player.currentMediaItem?.mediaMetadata
        val currentItem = player.currentMediaItem
        val sourceTag = currentItem?.mediaMetadata?.extras
            ?.getString(com.dubtonic.app.core.model.MediaItemKeys.SOURCE_TYPE)
        val localSource = sourceTag == AudioSourceType.LOCAL.name ||
            currentItem?.localConfiguration?.uri?.scheme in setOf("content", "file")
        val source = when {
            currentItem == null -> null
            localSource -> PlaybackSource.LOCAL
            sourceTag == AudioSourceType.YT_MUSIC.name ||
                AudioSourceType.isYoutubeId(currentItem.mediaId) -> PlaybackSource.YT_MUSIC
            else -> PlaybackSource.SUBSONIC
        }
        // Rebuilding the whole queue on every player event is wasted work for a 2000-track
        // session. Even timeline events can arrive around a track transition, so only remap
        // when the item count changed or a cheap first/middle/last check differs.
        val count = player.mediaItemCount
        val queueLooksSame = cachedQueue.size == count && count > 0 &&
            cachedQueue.first().mediaId == player.getMediaItemAt(0).mediaId &&
            cachedQueue[count / 2].mediaId == player.getMediaItemAt(count / 2).mediaId &&
            cachedQueue.last().mediaId == player.getMediaItemAt(count - 1).mediaId
        val rebuildQueue = cachedQueue.size != count || (timelineChanged && !queueLooksSame)
        if (rebuildQueue) {
            cachedQueue = (0 until player.mediaItemCount).map { index ->
                val item = player.getMediaItemAt(index)
                val itemMetadata = item.mediaMetadata
                val itemTag = itemMetadata.extras?.getString(
                    com.dubtonic.app.core.model.MediaItemKeys.SOURCE_TYPE,
                )
                val itemLocal = itemTag == AudioSourceType.LOCAL.name ||
                    item.localConfiguration?.uri?.scheme in setOf("content", "file")
                PlaybackQueueItem(
                    mediaId = item.mediaId,
                    title = itemMetadata.title?.toString().orEmpty(),
                    artist = itemMetadata.artist?.toString().orEmpty(),
                    artworkUri = artworkOverrides[item.mediaId] ?: itemMetadata.artworkUri,
                    durationMs = (itemMetadata.durationMs ?: 0L).coerceAtLeast(0L),
                    source = when {
                        itemLocal -> PlaybackSource.LOCAL
                        itemTag == AudioSourceType.YT_MUSIC.name ||
                            AudioSourceType.isYoutubeId(item.mediaId) -> PlaybackSource.YT_MUSIC
                        else -> PlaybackSource.SUBSONIC
                    },
                )
            }
        }
        val queue = cachedQueue
        val position = player.currentPosition.coerceAtLeast(0)
        val mediaId = player.currentMediaItem?.mediaId.orEmpty()
        _positionMs.value = position
        _state.value = PlaybackUiState(
            isConnected = true,
            title = metadata?.title?.toString().orEmpty(),
            artist = metadata?.artist?.toString().orEmpty(),
            album = metadata?.albumTitle?.toString().orEmpty(),
            artworkUri = artworkOverrides[mediaId] ?: metadata?.artworkUri,
            trackId = player.currentMediaItem?.mediaId.orEmpty(),
            isLocalSource = localSource,
            source = source,
            isPlaying = player.isPlaying,
            isBuffering = player.playbackState == Player.STATE_BUFFERING,
            hasQueue = player.mediaItemCount > 0,
            positionMs = position,
            durationMs = player.duration.takeIf { it > 0 } ?: 0,
            shuffleEnabled = player.shuffleModeEnabled,
            repeatMode = player.repeatMode,
            queue = queue,
            currentIndex = player.currentMediaItemIndex,
        )
        startProgressUpdates(player)
    }

    private fun startProgressUpdates(player: Player) {
        progressJob?.cancel()
        if (!player.isPlaying) return
        progressJob = scope.launch {
            while (isActive) {
                delay(500)
                _positionMs.value = player.currentPosition.coerceAtLeast(0)
            }
        }
    }
}
