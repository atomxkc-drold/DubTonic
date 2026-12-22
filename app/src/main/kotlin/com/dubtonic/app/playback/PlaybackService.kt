package com.dubtonic.app.playback

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.LibraryParams
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.dubtonic.app.MainActivity
import com.dubtonic.app.R
import com.dubtonic.app.domain.repository.MusicRepository
import com.dubtonic.app.playback.audio.CrossfadeController
import com.dubtonic.app.ui.image.AppImageLoader
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.ExecutorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.future
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(UnstableApi::class)
@AndroidEntryPoint
class PlaybackService : MediaLibraryService() {

    @Inject lateinit var engine: PlaybackEngine
    @Inject lateinit var resolver: MediaItemResolver
    @Inject lateinit var libraryTree: LibraryTree
    @Inject lateinit var resumptionStore: PlaybackResumptionStore
    @Inject lateinit var musicRepository: MusicRepository
    @Inject lateinit var crossfade: CrossfadeController
    @Inject lateinit var imageLoader: AppImageLoader
    @Inject lateinit var settingsRepository: com.dubtonic.app.domain.repository.SettingsRepository
    @Inject lateinit var smartIndex: com.dubtonic.app.feature.smart.SmartIndex

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val playerScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    // Notification actions: shuffle on the back slot (left) and like on the forward slot
    // (right), around the play/pause button the media notification keeps in the centre.
    private val shuffleCommand = SessionCommand(ACTION_SHUFFLE, android.os.Bundle.EMPTY)
    private val repeatCommand = SessionCommand(ACTION_REPEAT, android.os.Bundle.EMPTY)
    private val aiShuffleCommand = SessionCommand(ACTION_AI_SHUFFLE, android.os.Bundle.EMPTY)
    private val likeCommand = SessionCommand(ACTION_LIKE, android.os.Bundle.EMPTY)

    @Volatile private var likeIconStyle = "THUMBS_UP"
    @Volatile private var leftAction = "SHUFFLE"
    @Volatile private var currentLiked = false

    private fun notificationButtons(liked: Boolean): List<CommandButton> {
        val (leftIcon, leftCommand, leftLabel) = when (leftAction) {
            "REPEAT" -> Triple(R.drawable.ic_notif_repeat, repeatCommand, "Repeat")
            "AI_SHUFFLE" -> Triple(R.drawable.ic_notif_sparkle, aiShuffleCommand, "AI shuffle")
            else -> Triple(R.drawable.ic_notif_shuffle, shuffleCommand, "Shuffle")
        }
        val heart = likeIconStyle == "HEART"
        val rightIcon = when {
            heart && liked -> R.drawable.ic_notif_heart_filled
            heart -> R.drawable.ic_notif_heart
            liked -> R.drawable.ic_notif_like_filled
            else -> R.drawable.ic_notif_like
        }
        // Only the transport goes into the preferences: previous on the back slot and next
        // on the forward slot. Adding custom buttons here makes some Android builds drop the
        // whole row down to play/pause, so the custom actions stay out of the notification.
        return listOf(
            CommandButton.Builder(CommandButton.ICON_PREVIOUS)
                .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
                .setSlots(CommandButton.SLOT_BACK)
                .setDisplayName("Previous")
                .build(),
            CommandButton.Builder(CommandButton.ICON_NEXT)
                .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
                .setSlots(CommandButton.SLOT_FORWARD)
                .setDisplayName("Next")
                .build(),
        )
    }

    private fun updateNotificationButtons(liked: Boolean) {
        if (::librarySession.isInitialized) {
            val buttons = notificationButtons(liked)
            librarySession.setMediaButtonPreferences(buttons)
        }
    }
    // BitmapLoader's contract is synchronous, so artwork is decoded off the main thread.
    private val artworkExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private lateinit var librarySession: MediaLibrarySession

    private val playerListener = object : Player.Listener {

        override fun onPlayerError(error: PlaybackException) {
            engine.onPlaybackError(error)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_READY) engine.onPlaybackSuccess()
            if (playbackState == Player.STATE_ENDED) {
                val mediaId = runCatching { engine.player.currentMediaItem?.mediaId }.getOrNull()
                if (mediaId != null) {
                    scope.launch { runCatching { musicRepository.scrobble(mediaId) } }
                }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            persistQueue()
            crossfade.onTransition(engine.player)
            preloadNextArtwork()
            if (mediaItem != null) {
                // A started track counts for Home's History, Top 10 and Discover shelves.
                scope.launch { runCatching { musicRepository.recordPlay(mediaItem.mediaId) } }
                scope.launch {
                    val track = runCatching { musicRepository.track(mediaItem.mediaId) }.getOrNull()
                    engine.onTrackChanged(track)
                    currentLiked = track?.isFavorite == true
                    kotlinx.coroutines.withContext(Dispatchers.Main) {
                        updateNotificationButtons(currentLiked)
                    }
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady) persistQueue()
        }
    }

    override fun onCreate() {
        super.onCreate()
        engine.ensureCreated()
        engine.player.addListener(playerListener)
        crossfade.attach(engine.player, playerScope)

        librarySession = MediaLibrarySession.Builder(this, engine.player, libraryCallback)
            .setSessionActivity(openAppIntent())
            .setMediaButtonPreferences(notificationButtons(liked = false))
            .setBitmapLoader(SubsonicBitmapLoader(imageLoader, artworkExecutor))
            .build()

        setMediaNotificationProvider(FiveButtonNotificationProvider(this))

        scope.launch {
            settingsRepository.settings.collect { saved ->
                likeIconStyle = saved.ui.notificationLikeIcon
                leftAction = saved.ui.notificationLeftAction
                kotlinx.coroutines.withContext(Dispatchers.Main) {
                    updateNotificationButtons(currentLiked)
                }
            }
        }
    }

    override fun onGetSession(
        controllerInfo: MediaSession.ControllerInfo,
    ): MediaLibrarySession = librarySession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = engine.player
        val idle = !player.playWhenReady ||
            player.mediaItemCount == 0 ||
            player.playbackState == Player.STATE_ENDED
        if (idle) stopSelf()
    }

    override fun onDestroy() {
        runCatching { persistQueue() }
        engine.player.removeListener(playerListener)
        if (::librarySession.isInitialized) librarySession.release()
        crossfade.release()
        artworkExecutor.shutdown()
        playerScope.cancel()
        scope.cancel()
        engine.release()
        super.onDestroy()
    }

    private fun preloadNextArtwork() {
        val player = runCatching { engine.player }.getOrNull() ?: return
        val nextIndex = player.currentMediaItemIndex + 1
        if (nextIndex in 0 until player.mediaItemCount) {
            imageLoader.preload(player.getMediaItemAt(nextIndex).mediaMetadata.artworkUri)
        }
        imageLoader.preload(player.currentMediaItem?.mediaMetadata?.artworkUri)
    }

    private fun persistQueue() {
        val player = runCatching { engine.player }.getOrNull() ?: return
        if (player.mediaItemCount == 0) return
        val count = minOf(player.mediaItemCount, MAX_STORED_ITEMS)
        val items = (0 until count).map { index -> player.getMediaItemAt(index) }
        resumptionStore.save(items, player.currentMediaItemIndex, player.currentPosition)
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private val libraryCallback = object : MediaLibrarySession.Callback {

        /**
         * Advertise the notification's custom commands to every controller. Media3 hides a
         * command button whose session command is not in the controller's available set, so
         * without this the notification falls back to prev/play/next.
         */
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): MediaSession.ConnectionResult {
            val commands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                .buildUpon()
                .add(shuffleCommand)
                .add(repeatCommand)
                .add(aiShuffleCommand)
                .add(likeCommand)
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(commands)
                .setMediaButtonPreferences(notificationButtons(currentLiked))
                .build()
        }

        override fun onGetLibraryRoot(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<MediaItem>> =
            Futures.immediateFuture(LibraryResult.ofItem(libraryTree.root(), params))

        override fun onGetChildren(
            session: MediaLibrarySession,
            browser: MediaSession.ControllerInfo,
            parentId: String,
            page: Int,
            pageSize: Int,
            params: LibraryParams?,
        ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> =
            Futures.immediateFuture(
                LibraryResult.ofItemList(
                    ImmutableList.copyOf(libraryTree.children(parentId, page, pageSize)),
                    params,
                )
            )

        override fun onAddMediaItems(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
            mediaItems: List<MediaItem>,
        ): ListenableFuture<List<MediaItem>> = scope.future {
            resolver.toPlayable(mediaItems)
        }

        override fun onPlaybackResumption(
            mediaSession: MediaSession,
            controller: MediaSession.ControllerInfo,
        ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> = scope.future {
            resolver.lastQueue()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: android.os.Bundle,
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_SHUFFLE -> {
                    val player = engine.player
                    player.shuffleModeEnabled = !player.shuffleModeEnabled
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                ACTION_REPEAT -> {
                    val player = engine.player
                    player.repeatMode = when (player.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                ACTION_AI_SHUFFLE -> {
                    scope.launch {
                        val player = engine.player
                        val current = player.currentMediaItem
                        val id = current?.mediaId
                        val hits = if (id != null) {
                            runCatching { smartIndex.moreLike(id, 40) }.getOrDefault(emptyList())
                        } else {
                            emptyList()
                        }
                        withContext(Dispatchers.Main) {
                            val byId = (0 until player.mediaItemCount).associate { index ->
                                player.getMediaItemAt(index).mediaId to player.getMediaItemAt(index)
                            }
                            val ordered = hits.mapNotNull { byId[it.trackId] }
                            if (ordered.size >= 5 && current != null) {
                                val queue = listOf(current) + ordered.filter {
                                    it.mediaId != current.mediaId
                                }
                                player.setMediaItems(queue, 0, 0L)
                                player.prepare()
                                player.play()
                            } else {
                                player.shuffleModeEnabled = true
                            }
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }

                ACTION_LIKE -> {
                    val mediaId = engine.player.currentMediaItem?.mediaId
                        ?: return Futures.immediateFuture(
                            SessionResult(SessionResult.RESULT_ERROR_INVALID_STATE),
                        )
                    scope.launch {
                        val track = runCatching { musicRepository.track(mediaId) }.getOrNull()
                        val liked = !(track?.isFavorite ?: false)
                        runCatching { musicRepository.toggleFavorite(mediaId, liked) }
                        kotlinx.coroutines.withContext(Dispatchers.Main) {
                            updateNotificationButtons(liked)
                        }
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_ERROR_NOT_SUPPORTED))
        }
    }

    private companion object {
        const val MAX_STORED_ITEMS = 1_000
        const val ACTION_SHUFFLE = "com.dubtonic.app.action.SHUFFLE"
        const val ACTION_REPEAT = "com.dubtonic.app.action.REPEAT"
        const val ACTION_AI_SHUFFLE = "com.dubtonic.app.action.AI_SHUFFLE"
        const val ACTION_LIKE = "com.dubtonic.app.action.LIKE"
    }
}

/**
 * Five-slot media notification: shuffle/left action, previous, play/pause, next and the like
 * button. DefaultMediaNotificationProvider only lays out back / play / forward, so the two
 * transport buttons are added here; the custom provider keeps prev/next on Android versions
 * that render the app's notification actions rather than SystemUI's media controls.
 */
@OptIn(UnstableApi::class)
private class FiveButtonNotificationProvider(context: Context) :
    DefaultMediaNotificationProvider(
        context,
        object : NotificationIdProvider {
            override fun getNotificationId(session: MediaSession): Int =
                DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID
        },
        "playback",
        R.string.playback_channel_name,
    ) {

    override fun getMediaButtons(
        session: MediaSession,
        playerCommands: Player.Commands,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        showPauseButton: Boolean,
    ): ImmutableList<CommandButton> {
        val previous = CommandButton.Builder(CommandButton.ICON_PREVIOUS)
            .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS)
            .setDisplayName("Previous")
            .build()
        val next = CommandButton.Builder(CommandButton.ICON_NEXT)
            .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT)
            .setDisplayName("Next")
            .build()
        val playPause = if (showPauseButton) {
            CommandButton.Builder(CommandButton.ICON_PAUSE)
                .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                .setDisplayName("Pause")
                .build()
        } else {
            CommandButton.Builder(CommandButton.ICON_PLAY)
                .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                .setDisplayName("Play")
                .build()
        }
        val back = mediaButtonPreferences.firstOrNull {
            it.slots.contains(CommandButton.SLOT_BACK)
        }
        val forward = mediaButtonPreferences.firstOrNull {
            it.slots.contains(CommandButton.SLOT_FORWARD)
        }
        val builder = ImmutableList.builder<CommandButton>()
        back?.let { builder.add(it) }
        builder.add(playPause)
        forward?.let { builder.add(it) }
        return builder.build()
    }
}
