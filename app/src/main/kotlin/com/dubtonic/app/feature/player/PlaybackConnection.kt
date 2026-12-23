package com.dubtonic.app.feature.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.PlaybackSource
import androidx.media3.session.SessionToken
import com.dubtonic.app.playback.PlaybackService
import dagger.hilt.android.qualifiers.ApplicationContext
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

/**
 * Single UI-side handle on the MediaSession. UI never touches ExoPlayer directly.
 */
@Singleton
class PlaybackConnection @Inject constructor(
    @ApplicationContext private val context: Context,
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
    private var controller: MediaController? = null
    private var connecting = false
    private var progressJob: Job? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) {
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
                    publish(mediaController)
                } finally {
                    connecting = false
                }
            },
            ContextCompat.getMainExecutor(context),
        )
    }

    fun play(items: List<MediaItem>, startIndex: Int = 0) {
        val controller = controller ?: return
        if (items.isEmpty()) return
        controller.shuffleModeEnabled = false
        controller.setMediaItems(items, startIndex.coerceIn(0, items.lastIndex), 0L)
        controller.prepare()
        controller.play()
    }

    fun playShuffled(items: List<MediaItem>) {
        val controller = controller ?: return
        if (items.isEmpty()) return
        controller.shuffleModeEnabled = true
        controller.setMediaItems(items.shuffled(), 0, 0L)
        controller.prepare()
        controller.play()
    }

    fun togglePlayPause() {
        controller?.let { if (it.isPlaying) it.pause() else it.play() }
    }

    fun next() {
        controller?.seekToNextMediaItem()
    }

    /** Stops playback and clears the queue, used by the mini player's swipe-down. */
    fun dismiss() {
        val controller = controller ?: return
        runCatching {
            controller.stop()
            controller.clearMediaItems()
        }
    }

    /** Restarts the current song; tapping again within the intro steps to the previous one. */
    fun previous() {
        controller?.seekToPrevious()
    }

    /** Insert right after the playing item, or start the session when nothing is queued. */
    fun playNext(items: List<MediaItem>) {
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
        val controller = controller ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.seekToDefaultPosition(index)
        controller.play()
        publish(controller)
    }

    fun removeQueueItem(index: Int) {
        val controller = controller ?: return
        if (index !in 0 until controller.mediaItemCount) return
        controller.removeMediaItem(index)
        publish(controller)
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs)
        controller?.let(::publish)
    }

    fun setShuffle(enabled: Boolean) {
        controller?.shuffleModeEnabled = enabled
    }

    fun cycleRepeatMode() {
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
            sourceTag == AudioSourceType.YT_MUSIC.name -> PlaybackSource.YT_MUSIC
            else -> PlaybackSource.SUBSONIC
        }
        // Rebuilding the whole queue on every player event is wasted work for a 2000-track
        // session; only a timeline change can alter the items.
        val rebuildQueue = timelineChanged || cachedQueue.size != player.mediaItemCount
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
                    artworkUri = itemMetadata.artworkUri,
                    durationMs = (itemMetadata.durationMs ?: 0L).coerceAtLeast(0L),
                    source = when {
                        itemLocal -> PlaybackSource.LOCAL
                        itemTag == AudioSourceType.YT_MUSIC.name -> PlaybackSource.YT_MUSIC
                        else -> PlaybackSource.SUBSONIC
                    },
                )
            }
        }
        val queue = cachedQueue
        val position = player.currentPosition.coerceAtLeast(0)
        _positionMs.value = position
        _state.value = PlaybackUiState(
            isConnected = true,
            title = metadata?.title?.toString().orEmpty(),
            artist = metadata?.artist?.toString().orEmpty(),
            album = metadata?.albumTitle?.toString().orEmpty(),
            artworkUri = metadata?.artworkUri,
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
