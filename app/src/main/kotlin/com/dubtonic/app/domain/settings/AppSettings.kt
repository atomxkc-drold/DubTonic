package com.dubtonic.app.domain.settings

import com.dubtonic.app.core.model.NetworkType
import kotlinx.serialization.Serializable

@Serializable
data class AppSettings(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    /**
     * False only for a fresh install. Existing installs were migrated to true so an
     * update never drops someone back onto the welcome screen.
     */
    val onboardingCompleted: Boolean = false,
    val playback: PlaybackSettings = PlaybackSettings(),
    val ui: UiSettings = UiSettings(),
    val library: LibrarySettings = LibrarySettings(),
    val cache: CacheSettings = CacheSettings(),
    val network: NetworkSettings = NetworkSettings(),
    val artwork: ArtworkSettings = ArtworkSettings(),
    val youtube: YoutubeSettings = YoutubeSettings(),
    val streamLinks: StreamLinkSettings = StreamLinkSettings(),
    /** SAF tree URIs the user picked for on-device playback, newest last. */
    val localFolders: List<String> = emptyList(),
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION: Int = 7
    }
}

/**
 * External artist metadata. Portraits, fanart and bios come from TheAudioDB; turning this
 * off keeps artist pages on the server's own artwork and makes no outbound request.
 */
@Serializable
enum class SwipeRightAction { QUEUE, PLAY_NEXT }

@Serializable
enum class SwipeLeftAction { REMOVE, HIDE }

@Serializable
enum class MetadataProvider {
    /** TheAudioDB: curated portraits, fanart and a written biography. */
    AUDIODB,

    /** MusicBrainz plus its Wikipedia link: factual artist data, portrait and summary. */
    MUSICBRAINZ,

    /** Last.fm: listener-written biography, portraits and tags. */
    LASTFM,
}

@Serializable
data class ArtworkSettings(
    val onlineArtistArtwork: Boolean = true,
    /** Which external source fills artist portraits, fanart and bios. */
    val metadataProvider: MetadataProvider = MetadataProvider.AUDIODB,
)

/**
 * YouTube Music is an official web surface, not a Subsonic backend. The toggle controls
 * whether the source pill and its Settings group are exposed; sign-in happens on Google's
 * own page inside the embedded web player.
 */
@Serializable
data class YoutubeSettings(
    val enabled: Boolean = true,
    /** Packages offered on the YT Music download button, newest choice order kept. */
    val downloadApps: List<String> = emptyList(),
)

/** Streaming-service icons on artist pages, and which services they include. */
@Serializable
data class StreamLinkSettings(
    val enabled: Boolean = true,
    val platforms: Set<com.dubtonic.app.domain.stream.StreamPlatform> =
        com.dubtonic.app.domain.stream.StreamPlatform.entries.toSet(),
)

@Serializable
data class BufferProfile(
    val targetBufferMb: Int = 64,
    val minBufferMs: Long = 30_000,
    val maxBufferMs: Long = 600_000,
    val bufferForPlaybackMs: Long = 1_500,
    val bufferForPlaybackAfterRebufferMs: Long = 3_000,
    val backBufferMs: Long = 30_000,
)

@Serializable
data class PlaybackSettings(
    val wifiBuffer: BufferProfile = BufferProfile(),
    val cellularBuffer: BufferProfile = BufferProfile(
        targetBufferMb = 24,
        minBufferMs = 15_000,
        maxBufferMs = 180_000,
        bufferForPlaybackMs = 1_500,
        bufferForPlaybackAfterRebufferMs = 4_000,
        backBufferMs = 15_000,
    ),
    val skipSilence: Boolean = false,
    val pauseOnHeadphonesDisconnect: Boolean = true,
    val resumeQueueOnStart: Boolean = true,
    val crossfadeMs: Int = 0,
    /**
     * Bypass the custom audio sink and DSP chain entirely and let Media3 build its default
     * software sink. A plain sink ruling the artifact out (or not) localises a pitch fault
     * to our processor chain faster than reading logs.
     */
    val audioCompatibilityMode: Boolean = false,
    val replayGain: ReplayGainSettings = ReplayGainSettings(),
    val equalizer: EqualizerSettings = EqualizerSettings(),
) {
    fun bufferFor(network: NetworkType): BufferProfile =
        if (network == NetworkType.WIFI) wifiBuffer else cellularBuffer
}

@Serializable
enum class ReplayGainMode {
    OFF,
    TRACK,
    ALBUM,
}

@Serializable
data class ReplayGainSettings(
    val enabled: Boolean = true,
    val mode: ReplayGainMode = ReplayGainMode.TRACK,
    val preampDb: Float = 0f,
    val preventClipping: Boolean = true,
)

@Serializable
enum class BandType {
    PEAKING,
    LOW_SHELF,
    HIGH_SHELF,
}

@Serializable
data class EqualizerBand(
    val frequencyHz: Float = 1_000f,
    val gainDb: Float = 0f,
    val q: Float = 1.41f,
    val type: BandType = BandType.PEAKING,
)

val DefaultEqualizerBands: List<EqualizerBand> = listOf(
    31f, 62f, 125f, 250f, 500f, 1_000f, 2_000f, 4_000f, 8_000f, 16_000f,
).map { frequency ->
    EqualizerBand(
        frequencyHz = frequency,
        type = when (frequency) {
            31f -> BandType.LOW_SHELF
            16_000f -> BandType.HIGH_SHELF
            else -> BandType.PEAKING
        },
    )
}

@Serializable
data class EqualizerSettings(
    val enabled: Boolean = false,
    val preampDb: Float = 0f,
    val bands: List<EqualizerBand> = DefaultEqualizerBands,
)

/** Stable keys for the collapsible Settings groups; persisted so folds survive a visit. */
object SettingsSectionKeys {
    const val SERVER = "server"
    const val LOCAL = "local"
    const val APPEARANCE = "appearance"
    const val PLAYBACK = "playback"
    const val AUDIO = "audio"
    const val LIBRARY = "library"
    const val NETWORK = "network"
    const val YOUTUBE = "youtube"
    const val STREAM_LINKS = "stream_links"

    val All: List<String> = listOf(
        SERVER, LOCAL, APPEARANCE, PLAYBACK, AUDIO, LIBRARY, NETWORK, YOUTUBE, STREAM_LINKS,
    )
}

/** How extracted album art colours are pushed into the UI. */
@Serializable
enum class AlbumColorMode {
    /** Soft, desaturated artwork tones. */
    MUTED,

    /** Saturated, high-energy artwork tones. The default look. */
    VIBRANT,

    /** Grayscale: album art still drives light and shade, but never hue. */
    MONOCHROME,
}

@Serializable
enum class TimeMachineLens {
    /** Lossless / Hi-Res / Lossy split, read from each file's own format. */
    QUALITY,

    SONG_YEAR,
    GENRE,
    USER_PLAYS,
}

@Serializable
enum class UndatedTrackMode {
    HIDDEN,
    INCLUDED,
    ONLY,
}

/** Which scroll blur is active. Only one can run at a time. */
@Serializable
enum class ScrollBlurMode {
    OFF,

    /** Smear the scrolling content while a finger moves it. */
    MOTION,

    /** Pin a frosted top bar that blurs whatever scrolls behind it. */
    STICKY,
}

/** How the Home storage panel draws its meters. */
@Serializable
enum class StorageGraphStyle {
    /** Capsule tracks and fills, like the rest of the pill language. */
    ROUNDED,

    /** A segmented block meter, closer to a hardware bar graph. */
    BAR,
}

@Serializable
data class UiSettings(
    val blurRadiusDp: Int = 40,
    /** Paint the current album art, heavily blurred, behind every screen. */
    val albumArtBackground: Boolean = false,
    val glassAlpha: Float = 0.18f,
    /** How see-through the Home section title pills are: 0 is solid, 0.7 is mostly clear. */
    val pillTransparency: Float = 0.35f,
    /** Backdrop blur behind every pill, in dp. 0 turns it off. */
    val pillBlurDp: Int = 16,
    /** Custom library title; blank falls back to the server's library name, then the username. */
    val libraryTitle: String = "",
    /** Custom library image copied into app storage; null falls back to the server's image. */
    val libraryImagePath: String? = null,
    val animationScale: Float = 1f,
    val albumColorMode: AlbumColorMode = AlbumColorMode.VIBRANT,
    val reducedMotion: Boolean = false,
    /** Which scroll blur runs; [ScrollBlurMode.MOTION] and [ScrollBlurMode.STICKY] never both. */
    val scrollBlurMode: ScrollBlurMode = ScrollBlurMode.MOTION,
    /**
     * Pre-v6 switch. Kept only so the v6 migration in SettingsEngine can read it; everything
     * else reads [scrollBlurMode].
     */
    val scrollMotionBlur: Boolean = true,
    /** Dial from 0 (off) to 100 (strongest). */
    val motionBlurIntensity: Int = 55,
    /** How the Music Dial section dresses the era dial with album art. */
    val timeMachineMotion: TimeMachineMotion = TimeMachineMotion.ORBIT,
    /** Order of the Home shelf pills. Names are checked in SettingsEngine. */
    val homeShelfOrder: List<String> = HomeShelfOrder.Default,
    /** Display mode per shelf id: GRID, CARDS or COMPACT. */
    val homeShelfModes: Map<String, String> = emptyMap(),
    /** Strength of extracted album colors, from neutral glass to vivid accents. */
    val tintIntensity: Float = 1f,
    /** Blur applied to full-screen artwork backdrops. */
    val backdropBlurRadiusDp: Int = 38,
    /** Fade for heading text only. 0 keeps it solid. */
    val titleTransparency: Float = 0f,
    /** Fade for supporting text only. */
    val subtitleTransparency: Float = 0f,
    /** Fade for card and pill fills, leaving the backdrop visible. */
    val backgroundTransparency: Float = 0f,
    /**
     * Light theme only. Lifts the soft grey canvas toward paper white without touching the
     * cards, so white surfaces keep black ink and stay as readable as the dark theme.
     * 0 keeps the existing grey wall, 1 is pure white.
     */
    val lightBackgroundWhite: Float = 0f,
    /** Send playing-now and played listens to ListenBrainz with the built-in token. */
    val scrobbleListenBrainz: Boolean = true,
    /** What a right swipe does on any song list. */
    val swipeRightAction: SwipeRightAction = SwipeRightAction.QUEUE,
    /** What a left swipe does on any song list. */
    val swipeLeftAction: SwipeLeftAction = SwipeLeftAction.HIDE,
    /** Multiplier for every elevation shadow, 0 (flat) to 2. */
    val shadowScale: Float = 1f,
    /** ARGB tint for elevation shadows, or null for the neutral diffused black. */
    val shadowTintArgb: Int? = null,
    /** Pulse: elevation shadows swell and brighten with the beat of the playing track. */
    val pulseShadows: Boolean = true,
    /** How hard Pulse moves the halos, 0 (still) to 1. */
    val pulseStrength: Float = 0.7f,
    /** Battery percentage drawn as a glowing outline around the Bluetooth chip. */
    val showBatteryOutline: Boolean = true,
    /** Per-service credentials typed in Settings; blank falls back to the build token. */
    val lastFmApiKey: String = "",
    val listenBrainzToken: String = "",
    val musicBrainzToken: String = "",
    val audioDbKey: String = "",
    /** Most recent search terms, newest first. Shared by server and YouTube search. */
    val searchHistory: List<String> = emptyList(),
    /** Blocks uncached external artwork, metadata and audio requests. */
    val privacyKillSwitch: Boolean = false,
    /** Pre-caches favorites and recently played tracks for offline playback. */
    val smartOfflineBuffer: Boolean = false,
    val timeMachineLens: TimeMachineLens = TimeMachineLens.QUALITY,
    val undatedTrackMode: UndatedTrackMode = UndatedTrackMode.HIDDEN,
    val globalStreamsOptIn: Boolean = false,
    val ringSpinSensitivity: Float = 1f,
    /** Settings groups the user folded away; stable ids live in [SettingsSectionKeys]. */
    val collapsedSettingsSections: List<String> = emptyList(),
    /** Margins around the Now Playing artwork: 0 small, 1 medium, 2 large. */
    val nowPlayingArtSize: Int = 1,
    /** Last library filter chip the user picked: ALL, FAVORITES, DOWNLOADED or LOCAL. */
    val libraryFilter: String = "ALL",
    /** Drives the live spectrum. Off skips the per-buffer analysis in the audio chain. */
    val visualizerEnabled: Boolean = true,
    /** Swipe a library row to the right to append it to Up Next. */
    val swipeToQueue: Boolean = true,
    /** Seed of the last Sonic Flow queue, so the arc reopens where the user left it. */
    val lastSonicFlowTrackId: String? = null,
    /** Rounded capsules or a segmented bar meter for the Home storage graph. */
    val storageGraphStyle: StorageGraphStyle = StorageGraphStyle.ROUNDED,
    /** Saved appearance snapshots, newest last. */
    val themePresets: List<ThemePreset> = emptyList(),
    /** Saved blurred album backdrops, newest last. */
    val albumBackdrops: List<SavedBackdrop> = emptyList(),
    /** Id of the Album Backdrop painted behind the whole app; null keeps live art/flat canvas. */
    val appBackdropId: String? = null,
    /** Palette pinned by an applied preset; null keeps colours following the artwork. */
    val forcedPalette: StoredPalette? = null,
    /** Which saved preset is currently applied, for the tick in Settings. */
    val appliedThemePresetId: String? = null,
)

/** A palette captured from album art so a preset can keep its colours without that album. */
@Serializable
data class StoredPalette(
    val primary: Long,
    val secondary: Long,
    val background: Long,
    val onPrimary: Long,
    val accents: List<Long> = emptyList(),
)

/**
 * One saved theme: the appearance controls plus, optionally, the palette that was on screen
 * when it was saved. A preset without colours leaves the app following each album's art.
 */
@Serializable
data class ThemePreset(
    val id: String,
    val name: String,
    val createdAtMs: Long = 0L,
    val colors: StoredPalette? = null,
    val tintIntensity: Float = 1f,
    val pillTransparency: Float = 0.35f,
    val pillBlurDp: Int = 16,
    val blurRadiusDp: Int = 40,
    val backdropBlurRadiusDp: Int = 38,
    val glassAlpha: Float = 0.18f,
    val albumColorMode: AlbumColorMode = AlbumColorMode.VIBRANT,
    val animationScale: Float = 1f,
    val reducedMotion: Boolean = false,
    val scrollBlurMode: ScrollBlurMode = ScrollBlurMode.MOTION,
    val motionBlurIntensity: Int = 55,
    val nowPlayingArtSize: Int = 1,
)

/**
 * One saved Album Backdrop: the blurred cover that paints the app plus the album it came
 * from. [backdropFile] and [artFile] are file names inside the app's private backdrop
 * folder; the small art copy is what the Settings row shows as a badge.
 */
@Serializable
data class SavedBackdrop(
    val id: String,
    val backdropFile: String,
    val artist: String = "",
    val album: String = "",
    val title: String = "",
    val savedAtMs: Long = 0L,
    val artFile: String? = null,
)

/** The shelves a user can swipe through on Home, in place of the mood launchpad. */
enum class HomeShelf { HISTORY, FAVORITES, PLAYLISTS, DISCOVER }

object HomeShelfOrder {
    val Default: List<String> = HomeShelf.entries.map { it.name }
}

/** How one shelf draws its items. Compact mirrors the Library track row. */
enum class HomeShelfMode { GRID, CARDS, COMPACT }

enum class TimeMachineMotion {
    OFF,

    /** One cover per decade, riding the same slow spin as the dial halo. */
    ORBIT,

    /** Covers drifting up over the top half of the ring. */
    CASCADE,

    /** Covers falling down the section, matrix style. */
    RAIN,
}

@Serializable
data class LibrarySettings(
    val syncIntervalMinutes: Int = 360,
    val syncOnWifiOnly: Boolean = true,
    /**
     * Server music-folder ids to sync. Empty means every folder the server exposes.
     * Picking one folder is how a server that scans the same album twice is de-duplicated.
     */
    val musicFolderIds: List<String> = emptyList(),
)

/** Eviction is LRU by last-modified time; see AudioCacheEvictor. */
@Serializable
data class CacheSettings(
    val imageDiskMb: Int = 512,
    val imageMemoryPercent: Int = 20,
    val audioCacheMb: Int = 4_096,
    val maxAgeDays: Int = 30,
)

@Serializable
enum class AudioCodec {
    ORIGINAL,
    MP3,
    AAC,
    OPUS,
    FLAC;

    /** Original and FLAC are bit-exact; the bitrate slider is meaningless for both. */
    val isLossless: Boolean get() = this == ORIGINAL || this == FLAC

    val minBitrateKbps: Int get() = when (this) {
        ORIGINAL, FLAC -> 0
        OPUS -> 32
        MP3, AAC -> 64
    }

    val maxBitrateKbps: Int get() = when (this) {
        ORIGINAL, FLAC -> 0
        OPUS -> 192
        MP3, AAC -> 320
    }

    val defaultBitrateKbps: Int get() = when (this) {
        ORIGINAL, FLAC -> 0
        OPUS -> 128
        MP3 -> 192
        AAC -> 160
    }

    /** Keeps a hand-edited or previously stored bitrate inside this codec's sane band. */
    fun coerceBitrate(kbps: Int): Int {
        if (isLossless) return 0
        return kbps.coerceIn(minBitrateKbps, maxBitrateKbps)
    }
}

@Serializable
data class TranscodeProfile(
    val enabled: Boolean = false,
    val codec: AudioCodec = AudioCodec.ORIGINAL,
    val maxBitrateKbps: Int = 0,
)

@Serializable
data class NetworkSettings(
    val wifiTranscode: TranscodeProfile = TranscodeProfile(),
    val cellularTranscode: TranscodeProfile = TranscodeProfile(
        enabled = true,
        codec = AudioCodec.MP3,
        maxBitrateKbps = 128,
    ),
    val allowMeteredStreaming: Boolean = true,
    val preferLocalCopy: Boolean = true,
) {
    fun transcodeFor(network: NetworkType): TranscodeProfile =
        if (network == NetworkType.WIFI) wifiTranscode else cellularTranscode
}
