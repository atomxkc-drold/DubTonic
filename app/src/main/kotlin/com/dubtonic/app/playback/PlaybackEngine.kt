package com.dubtonic.app.playback

import android.content.Context
import android.media.AudioManager
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import com.dubtonic.app.core.model.AudioSourceType
import com.dubtonic.app.core.model.Track
import com.dubtonic.app.data.connectivity.ConnectivityMonitor
import com.dubtonic.app.data.remote.youtube.YoutubeStreamResolver
import com.dubtonic.app.domain.settings.EqualizerSettings
import com.dubtonic.app.domain.repository.SettingsRepository
import com.dubtonic.app.playback.audio.AudioLevelTap
import com.dubtonic.app.playback.audio.AudioDiagnostics
import com.dubtonic.app.playback.audio.DspRenderersFactory
import com.dubtonic.app.playback.audio.ParametricEqProcessor
import com.dubtonic.app.playback.audio.ReplayGainController
import com.dubtonic.app.playback.audio.VisualizerProcessor
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

@OptIn(UnstableApi::class)
@Singleton
class PlaybackEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val buffering: BufferingPolicy,
    private val settings: SettingsRepository,
    private val connectivity: ConnectivityMonitor,
    private val replayGain: ReplayGainController,
    private val audioLevelTap: AudioLevelTap,
    private val dataSourceFactory: DataSource.Factory,
    private val streamFallback: StreamPlaybackFallback,
    private val youtubeStreams: YoutubeStreamResolver,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var settingsJob: Job? = null
    private var exoPlayer: ExoPlayer? = null
    private var consecutiveErrors = 0
    private var currentTrack: Track? = null
    private var eqProcessor: ParametricEqProcessor? = null
    private var waitingForNetwork = false

    val player: ExoPlayer
        get() = checkNotNull(exoPlayer) { "PlaybackEngine.ensureCreated() was not called" }

    @OptIn(UnstableApi::class)
    fun ensureCreated() {
        if (exoPlayer != null) return

        val snapshot = settings.settings.value

        // Fresh processor instances per player build. Media3 binds an AudioProcessor to one
        // audio sink, so reusing the injected singletons across a release()/rebuild fed the
        // new player buffers stamped by the old one — the source of the screeching tracks.
        val equalizer = ParametricEqProcessor().also { it.update(snapshot.playback.equalizer) }
        eqProcessor = equalizer
        // Always in the chain, but inert while the user has the visualiser switched off, so
        // toggling it never rebuilds the player or interrupts playback.
        val visualizer = VisualizerProcessor(audioLevelTap)
            .also { it.enabled = snapshot.ui.visualizerEnabled }

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val compatibility = snapshot.playback.audioCompatibilityMode

        val renderers = if (compatibility) {
            // Plain Media3 sink: no EQ and no ReplayGain. The level tap is a pure pass-through
            // that only copies the buffer, so the visualiser still has data while nothing
            // about the audio itself is altered.
            DspRenderersFactory(context, listOf(visualizer))
        } else {
            DspRenderersFactory(
                context,
                listOf(replayGain.newProcessor(), equalizer, visualizer),
            ).setEnableAudioFloatOutput(true)
        }

        val mediaSourceFactory = DefaultMediaSourceFactory(context)
            .setDataSourceFactory(dataSourceFactory)

        exoPlayer = ExoPlayer.Builder(context, renderers)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(buffering.build(snapshot, connectivity.current()))
            .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
            .setHandleAudioBecomingNoisy(snapshot.playback.pauseOnHeadphonesDisconnect)
            .setSeekBackIncrementMs(5_000)
            .setSeekForwardIncrementMs(15_000)
            .build()
            .apply {
                setWakeMode(C.WAKE_MODE_NETWORK)
                skipSilenceEnabled = snapshot.playback.skipSilence
                repeatMode = Player.REPEAT_MODE_OFF
            }

        val audioManager = context.getSystemService(AudioManager::class.java)
        AudioDiagnostics.record(
            "player built compat=$compatibility" +
                " nativeRate=${audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_SAMPLE_RATE)}" +
                " burstFrames=${audioManager?.getProperty(AudioManager.PROPERTY_OUTPUT_FRAMES_PER_BUFFER)}",
        )

        // ExoPlayer is built on the service's main thread and rejects calls from any
        // other thread, so every settings write that touches the player stays on Main.
        settingsJob = scope.launch(Dispatchers.Main.immediate) {
            launch {
                // Compatibility mode must win over the equalizer, even when the user edits
                // a band while the bypass is switched on.
                settings.settings
                    .map { it.playback.audioCompatibilityMode to it.playback.equalizer }
                    .distinctUntilChanged()
                    .collect { (compatibilityOn, equalizerSettings) ->
                        equalizer.update(
                            if (compatibilityOn) {
                                EqualizerSettings(enabled = false)
                            } else {
                                equalizerSettings
                            },
                        )
                    }
            }
            launch {
                settings.settings
                    .map { it.playback.skipSilence }
                    .distinctUntilChanged()
                    .collect { enabled -> exoPlayer?.skipSilenceEnabled = enabled }
            }
            launch {
                settings.settings
                    .map { it.playback.audioCompatibilityMode }
                    .distinctUntilChanged()
                    .collect { enabled -> applyCompatibilityMode(enabled) }
            }
            launch {
                settings.settings
                    // The pulse reads the same bands as the visualiser, so the tap must run
                    // when either feature is on.
                    .map { it.ui.visualizerEnabled || it.ui.pulseShadows }
                    .distinctUntilChanged()
                    .collect { enabled ->
                        visualizer.enabled = enabled
                        if (!enabled) audioLevelTap.clear()
                    }
            }
            launch {
                // A stream that failed while offline parks the queue instead of skipping
                // through every song; resume it as soon as the network is back.
                connectivity.observe()
                    .map { it.online }
                    .distinctUntilChanged()
                    .collect { online ->
                        if (online && waitingForNetwork) {
                            waitingForNetwork = false
                            val player = exoPlayer ?: return@collect
                            consecutiveErrors = 0
                            player.prepare()
                            player.play()
                        }
                    }
            }
        }
    }

    fun onTrackChanged(track: Track?) {
        // A previous track's fallback must not leak into the next song.
        streamFallback.preferOriginal = false
        consecutiveErrors = 0
        waitingForNetwork = false
        currentTrack = track
        replayGain.onTrack(track)
    }

    /**
     * Applies (or lifts) the compatibility bypass on a player that is already running, so the
     * menu switch has an audible effect without restarting playback: the EQ is flattened and
     * ReplayGain returns to unity, which is the part of the chain a live player can change.
     */
    fun applyCompatibilityMode(enabled: Boolean) {
        val equalizerSettings = settings.settings.value.playback.equalizer
        eqProcessor?.update(if (enabled) EqualizerSettings(enabled = false) else equalizerSettings)
        if (enabled) {
            replayGain.refresh()
        } else {
            replayGain.onTrack(currentTrack)
        }
    }

    /**
     * Retries the current item twice, then moves on. The second retry asks for the
     * untranscoded stream, so a track the server cannot transcode on mobile data still
     * plays instead of being skipped. A dead network must not freeze the queue.
     */
    fun onPlaybackError(error: PlaybackException) {
        val player = exoPlayer ?: return
        // No network: hold the current song instead of burning through the queue with
        // errors. The connectivity collector above resumes it when the link returns.
        if (!connectivity.isOnline()) {
            waitingForNetwork = true
            consecutiveErrors = 0
            player.pause()
            return
        }
        waitingForNetwork = false
        consecutiveErrors += 1

        // A cached googlevideo URL may have expired or been tied to the old network; drop it
        // so the retry asks InnerTube for a fresh stream instead of failing on the same URL.
        AudioSourceType.youtubeVideoId(player.currentMediaItem?.mediaId)?.let { videoId ->
            runCatching { youtubeStreams.forget(videoId) }
        }

        when {
            consecutiveErrors == 1 -> player.prepare()
            consecutiveErrors == 2 && !streamFallback.preferOriginal -> {
                streamFallback.preferOriginal = true
                player.prepare()
            }
            player.hasNextMediaItem() -> {
                consecutiveErrors = 0
                streamFallback.preferOriginal = false
                player.seekToNextMediaItem()
                player.prepare()
            }
            else -> {
                streamFallback.preferOriginal = false
                player.pause()
            }
        }
    }

    fun onPlaybackSuccess() {
        consecutiveErrors = 0
        waitingForNetwork = false
        streamFallback.preferOriginal = false
    }

    fun release() {
        settingsJob?.cancel()
        settingsJob = null
        exoPlayer?.release()
        exoPlayer = null
        eqProcessor = null
    }
}
