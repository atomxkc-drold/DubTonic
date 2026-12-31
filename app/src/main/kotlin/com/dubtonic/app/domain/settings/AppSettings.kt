package com.dubtonic.app.domain.settings

import com.dubtonic.app.core.model.NetworkType
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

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
    /** System status/navigation bar visibility choices. */
    val systemBars: SystemBarsSettings = SystemBarsSettings(),
    /** First-run glass hints: enabled toggle and screens already toured. */
    val hints: HintSettings = HintSettings(),
    val streamLinks: StreamLinkSettings = StreamLinkSettings(),
    /** FFmpeg conversion applied to new offline downloads. */
    val downloads: DownloadAudioSettings = DownloadAudioSettings(),
    /** Order of the movable Now Playing sections, pills and circles. */
    val nowPlayingLayout: NowPlayingLayout = NowPlayingLayout(),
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
    /** YT Music library playlist browseIds pinned to the top, in pin order (max 5). */
    val pinnedPlaylists: List<String> = emptyList(),
    /** Hand YouTube Music playback to the installed PatchLab/Morphe patched app. */
    val usePatchedEngine: Boolean = false,
)

@Serializable
enum class BarVisibility(val label: String) {
    ALWAYS("Always"),
    HIDDEN("Hidden"),
    NOW_PLAYING_ONLY("Now Playing only"),
    HIDDEN_ON_NOW_PLAYING("Hide on Now Playing");

    fun visibleOn(nowPlaying: Boolean): Boolean = when (this) {
        ALWAYS -> true
        HIDDEN -> false
        NOW_PLAYING_ONLY -> nowPlaying
        HIDDEN_ON_NOW_PLAYING -> !nowPlaying
    }
}

@Serializable
data class SystemBarsSettings(
    val statusBar: BarVisibility = BarVisibility.ALWAYS,
    val navigationBar: BarVisibility = BarVisibility.ALWAYS,
)

@Serializable
data class HintSettings(
    val enabled: Boolean = true,
    /** Screen keys whose hint bubbles have already been shown once. */
    val visitedScreens: List<String> = emptyList(),
)

/** Streaming-service icons on artist pages, and which services they include. */
@Serializable
data class StreamLinkSettings(
    val enabled: Boolean = true,
    val platforms: Set<com.dubtonic.app.domain.stream.StreamPlatform> =
        com.dubtonic.app.domain.stream.StreamPlatform.entries.toSet(),
    /** User-picked app shortcuts and custom services shown beside the built-in links. */
    val customLinks: List<com.dubtonic.app.domain.stream.CustomStreamLink> = emptyList(),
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
    const val LISTS = "lists"
    const val PLAYBACK = "playback"
    const val AUDIO = "audio"
    const val LIBRARY = "library"
    const val DOWNLOADS = "downloads"
    const val NETWORK = "network"
    const val YOUTUBE = "youtube"
    const val STREAM_LINKS = "stream_links"

    val All: List<String> = listOf(
        SERVER, LOCAL, APPEARANCE, LISTS, PLAYBACK, AUDIO, LIBRARY, DOWNLOADS, NETWORK,
        YOUTUBE, STREAM_LINKS,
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

/** The slice "Radio from your shelf" deals its mixes by. Persisted until the user changes it. */
@Serializable
enum class RadioMixMode {
    /** Decades crossed with the first genre, the original mix deck. */
    DECADE_GENRE,

    /** Hi-Res, Lossless and Lossy shelves. */
    QUALITY,

    /** Heavy rotation down to never played. */
    MOST_PLAYED,

    /** Decades only, including an undated pile. */
    DATE,

    /** Genre only. */
    GENRE,

    /** Container / format shelves such as FLAC, MP3 or AAC. */
    FORMAT,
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

    /** One circle per source, diameter from the square root of its share. */
    BUBBLES,

    /** 10x10 grid: each cell is one percent of the collection. */
    WAFFLE,
}

/**
 * Built-in palettes selectable in Settings. Matte Frost is the original adaptive look;
 * every other entry mirrors a Tessera theme bundle and recolors the existing UI and
 * shadows without changing layout or motion.
 */
@Serializable(with = BuiltInThemeSerializer::class)
enum class BuiltInTheme {
    MATTE_FROST,
    PHOSPHOR,
    GLACIER,
    LINEN_PRESS,
    HARBOR_SLATE,
    MONOCHROME_INK,
    PAPER_TIGER,
    PAPER_TIGER_DARK,
    OLED,
    WHITEOUT,
    OLD_ANDROID,
    OLED_EMBER,
    WINDOWS_95,
    BRUTALIST_PAPER,
    TERMINAL_AMBER,
    SOLARIZED_PAPER,
    GRUVBOX,
}

/**
 * Old settings may name a theme that has been retired. Decode those to Matte Frost instead
 * of failing the whole settings file; keep the serialized names stable for the rest.
 */
object BuiltInThemeSerializer : KSerializer<BuiltInTheme> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        "com.dubtonic.app.domain.settings.BuiltInTheme",
        PrimitiveKind.STRING,
    )

    override fun serialize(encoder: Encoder, value: BuiltInTheme) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): BuiltInTheme {
        val raw = decoder.decodeString()
        return BuiltInTheme.entries.firstOrNull { it.name == raw } ?: BuiltInTheme.MATTE_FROST
    }
}

@Serializable
data class UiSettings(
    /** SYSTEM (follow the phone), LIGHT or DARK. */
    val themeMode: String = "SYSTEM",
    /** Built-in palette applied over the theme mode; Matte Frost is the original look. */
    val builtInTheme: BuiltInTheme = BuiltInTheme.MATTE_FROST,
    /** Per-category layouts for every non-Home list; pills is the default. */
    val listLayouts: ListLayoutSettings = ListLayoutSettings(),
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
    val motionBlurIntensity: Int = 40,
    /** How the Music Dial section dresses the era dial with album art. */
    val timeMachineMotion: TimeMachineMotion = TimeMachineMotion.ORBIT,
    /** The ALBUMS pill above the Music Dial: shows the cover ring around the dial. */
    val dialAlbumsVisible: Boolean = true,
    /** Which grouping the Radio from your shelf mixes use; stays until changed again. */
    val radioMixMode: RadioMixMode = RadioMixMode.DECADE_GENRE,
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
    /** Keeps favourited tracks downloaded on this phone, and fetches new favourites. */
    val downloadFavorites: Boolean = false,
    val timeMachineLens: TimeMachineLens = TimeMachineLens.QUALITY,
    val undatedTrackMode: UndatedTrackMode = UndatedTrackMode.HIDDEN,
    val globalStreamsOptIn: Boolean = false,
    val ringSpinSensitivity: Float = 1f,
    /** Settings groups the user folded away; stable ids live in [SettingsSectionKeys]. */
    val collapsedSettingsSections: List<String> = emptyList(),
    /** Margins around the Now Playing artwork: 0 small, 1 medium, 2 large. */
    val nowPlayingArtSize: Int = 1,
    /** Scales the whole app UI (pills, icons and text): 0.80–1.20. */
    val uiScale: Float = 1f,
    /** App-private file path of the user-picked background image, or null for the wash. */
    val customBackgroundPath: String? = null,
    /** Tint overlay strength over the custom background: 0 clear, 0.85 heavily tinted. */
    val customBackgroundTint: Float = 0.22f,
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
    val motionBlurIntensity: Int = 40,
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
    /** Song keys hidden from Library, Home, search and playlists. Long-press a row to hide. */
    val hiddenTrackKeys: Set<String> = emptySet(),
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
    FLAC,
    WAV;

    /** Original, FLAC and WAV are bit-exact; the bitrate slider is meaningless for them. */
    val isLossless: Boolean get() = this == ORIGINAL || this == FLAC || this == WAV

    val minBitrateKbps: Int get() = when (this) {
        ORIGINAL, FLAC, WAV -> 0
        OPUS -> 32
        MP3, AAC -> 64
    }

    val maxBitrateKbps: Int get() = when (this) {
        ORIGINAL, FLAC, WAV -> 0
        OPUS -> 192
        MP3, AAC -> 320
    }

    val defaultBitrateKbps: Int get() = when (this) {
        ORIGINAL, FLAC, WAV -> 0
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

/**
 * Local FFmpeg conversion for tracks saved for offline playback. This is deliberately
 * separate from [NetworkSettings.transcodeFor]: the server transcodes streams, while these
 * values drive the ffmpeg binary bundled in the app, so they can also control the sample
 * rate (a field the Subsonic API does not expose).
 */
@Serializable
data class DownloadAudioSettings(
    val convert: Boolean = false,
    val codec: AudioCodec = AudioCodec.AAC,
    val bitrateKbps: Int = 192,
    /** 0 keeps the source rate; any other value is the requested output rate. */
    val sampleRateHz: Int = 0,
    /** 0 keeps the source layout, 1 forces mono, 2 forces stereo. */
    val channels: Int = 0,
    /** 0 keeps the source depth; 16/24/32 force a depth where the codec supports it. */
    val bitDepth: Int = 0,
) {
    fun withConvert(enabled: Boolean): DownloadAudioSettings = copy(convert = enabled)

    /** Switching codecs keeps a safe bitrate and drops unsupported rates/depths. */
    fun withCodec(codec: AudioCodec): DownloadAudioSettings {
        val bitrate = if (codec.isLossless) {
            0
        } else {
            codec.coerceBitrate(
                bitrateKbps.takeIf { it > 0 } ?: codec.defaultBitrateKbps,
            )
        }
        return copy(
            codec = codec,
            bitrateKbps = bitrate,
            sampleRateHz = coerceSampleRate(codec, sampleRateHz),
            bitDepth = coerceBitDepth(codec, bitDepth),
        )
    }

    fun withBitrate(kbps: Int): DownloadAudioSettings =
        copy(bitrateKbps = codec.coerceBitrate(kbps))

    fun withSampleRate(hz: Int): DownloadAudioSettings =
        copy(sampleRateHz = coerceSampleRate(codec, hz))

    fun withChannels(channels: Int): DownloadAudioSettings =
        copy(channels = channels.coerceIn(0, 2))

    fun withBitDepth(depth: Int): DownloadAudioSettings =
        copy(bitDepth = coerceBitDepth(codec, depth))

    /** Depth to write for this codec, or null when the source/reference encoder decides. */
    fun targetBitDepth(sourceBitDepth: Int?): Int? {
        val supported = supportedBitDepths(codec)
        if (supported.isEmpty()) return null
        if (bitDepth > 0) return coerceBitDepth(codec, bitDepth)
        if (sourceBitDepth == null) {
            // WAV always writes a concrete PCM depth; FLAC can follow the input itself.
            return if (codec == AudioCodec.WAV) 16 else null
        }
        return coerceBitDepth(codec, sourceBitDepth)
    }

    companion object {
        /** Every rate the app offers, before a codec filters it down to what it can encode. */
        val CommonSampleRates: List<Int> =
            listOf(16_000, 22_050, 24_000, 32_000, 44_100, 48_000, 88_200, 96_000, 176_400, 192_000)

        /**
         * Encoders reject rates they cannot represent: Opus is fixed to 48 kHz (and accepts
         * only 8/12/16/24/48), LAME stops at 48 kHz, the native AAC encoder at 96 kHz.
         * FLAC is unrestricted within our band.
         */
        fun supportedSampleRates(codec: AudioCodec): List<Int> = when (codec) {
            AudioCodec.OPUS -> listOf(8_000, 12_000, 16_000, 24_000, 48_000)
            AudioCodec.MP3 -> listOf(
                8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000,
            )
            AudioCodec.AAC -> listOf(
                8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000,
                64_000, 88_200, 96_000,
            )
            AudioCodec.FLAC, AudioCodec.WAV, AudioCodec.ORIGINAL -> CommonSampleRates
        }

        /** Chips shown in Settings; 8/12 kHz remain reachable through Custom. */
        fun sampleRateChips(codec: AudioCodec): List<Int> =
            supportedSampleRates(codec).filter { it >= 16_000 }

        /** Keeps a stored or newly picked rate inside the codec's real capabilities. */
        fun coerceSampleRate(codec: AudioCodec, hz: Int): Int {
            if (hz <= 0) return 0
            val valid = supportedSampleRates(codec)
            if (hz in valid) return hz
            return valid.minByOrNull { kotlin.math.abs(it - hz) } ?: 48_000
        }

        /**
         * Depths a codec can actually write. Lossy codecs have no user-visible depth; FLAC
         * tops out at 24-bit in FFmpeg; WAV adds a true 32-bit PCM path.
         */
        fun supportedBitDepths(codec: AudioCodec): List<Int> = when (codec) {
            AudioCodec.WAV -> listOf(16, 24, 32)
            AudioCodec.FLAC -> listOf(16, 24)
            AudioCodec.ORIGINAL, AudioCodec.MP3, AudioCodec.AAC, AudioCodec.OPUS -> emptyList()
        }

        fun coerceBitDepth(codec: AudioCodec, depth: Int): Int {
            if (depth <= 0) return 0
            val valid = supportedBitDepths(codec)
            if (valid.isEmpty()) return 0
            if (depth in valid) return depth
            return valid.minByOrNull { kotlin.math.abs(it - depth) } ?: 0
        }

        fun bitDepthLabel(depth: Int): String =
            if (depth <= 0) "Source" else "$depth-bit"

        fun sampleRateLabel(hz: Int): String {
            if (hz == 0) return "Source"
            val whole = hz / 1_000
            val fraction = hz % 1_000
            if (fraction == 0) return "$whole kHz"
            val decimals = fraction.toString().padStart(3, '0').trimEnd('0')
            return "$whole.$decimals kHz"
        }
    }
}

@Serializable
data class NowPlayingLayout(
    /** Vertical section order. Album art sits above these and keeps its own size setting. */
    val sections: List<String> = DefaultSections,
    /** Order inside the title row: the title pill and the lyrics circle. */
    val title: List<String> = DefaultTitle,
    /** Order inside the badges/status row. */
    val badges: List<String> = DefaultBadges,
    /** Order inside the quick-action row. At most five are shown at once. */
    val actions: List<String> = DefaultActions,
    /** Order inside the transport row. */
    val transport: List<String> = DefaultTransport,
    /** WAVEFORM, LINE, BARS, DOTS, STEPS or WAVY. */
    val seekStyle: String = "WAVEFORM",
    /** ARC (Poweramp-style ring play button with progress) or CLASSIC row. */
    val transportStyle: String = "ARC",
    /** THUMBS_UP (default) or HEART. */
    val favoriteStyle: String = "THUMBS_UP",
    /** One of [LyricsIconStyles]. */
    val lyricsIconStyle: String = "LINES_NOTE",
    /** One of [DownloadIconStyles]. */
    val downloadIconStyle: String = "BLUE",
    /** One of [PlaylistIconStyles]. */
    val playlistIconStyle: String = "WHITE_PLUS",
    /** One of [MoreIconStyles]. */
    val moreIconStyle: String = "BLUE",
    /** Use the original lyrics, save, playlist, heart and menu marks. */
    val useDefaultIcons: Boolean = false,
) {
    fun normalized(): NowPlayingLayout {
        val known = ControlCatalog.toSet()
        // The old default quick action "ffmpeg" (which actually opened Lyrics) gives way
        // to the tag editor so existing installs see the edit icon without a reset.
        val upgraded = if ("edit" !in actions && "ffmpeg" in actions) {
            actions.map { if (it == "ffmpeg") "edit" else it }
        } else {
            actions
        }
        val cleanActions = upgraded.distinct().filter { it in known }
        // The 3-dot menu lives on the More circle; keep it available even after a custom
        // action selection so the user can always come back to this editor.
        val withMore = if ("more" in cleanActions) {
            cleanActions
        } else {
            (cleanActions.take(4) + "more")
        }.take(5)
        val cleanTransport = transport.distinct()
            .filter { it in known && it !in withMore }
            .take(5)
        return copy(
            sections = sections.normalizedWith(DefaultSections),
            title = title.normalizedWith(DefaultTitle),
            badges = badges.normalizedWith(DefaultBadges),
            actions = withMore,
            transport = cleanTransport,
            seekStyle = seekStyle.takeIf { it in SeekStyles } ?: SeekStyles.first(),
            transportStyle = transportStyle.takeIf { it in TransportStyles }
                ?: TransportStyles.first(),
            favoriteStyle = favoriteStyle.takeIf { it in FavoriteStyles } ?: FavoriteStyles.first(),
            lyricsIconStyle = lyricsIconStyle.takeIf { it in LyricsIconStyles }
                ?: "LINES_NOTE",
            downloadIconStyle = downloadIconStyle.takeIf { it in DownloadIconStyles }
                ?: "BLUE",
            playlistIconStyle = playlistIconStyle.takeIf { it in PlaylistIconStyles }
                ?: "WHITE_PLUS",
            moreIconStyle = moreIconStyle.takeIf { it in MoreIconStyles } ?: "BLUE",
            useDefaultIcons = true,
        )
    }

    private fun List<String>.normalizedWith(defaults: List<String>): List<String> {
        val known = defaults.toSet()
        val kept = distinct().filter { it in known }
        return kept + defaults.filterNot { it in kept }
    }

    companion object {
        val DefaultSections: List<String> = listOf(
            "title",
            "subtitle",
            "badges",
            "scrubber",
            "actions",
            "transport",
            "visualizer",
        )
        val DefaultTitle: List<String> = listOf("title", "lyrics")
        val DefaultBadges: List<String> = listOf("quality", "ring", "ping", "info", "share")
        val DefaultActions: List<String> = listOf(
            "edit",
            "download",
            "playlist",
            "device",
            "more",
        )
        val DefaultTransport: List<String> = listOf("queue", "prev", "play", "next", "heart")

        /** Actions available through the editor's "+" picker but not visible by default. */
        val ActionExtras: List<String> = listOf("mix", "lyrics", "queue", "favorite")

        /** Every item that may live in either control row. */
        val ControlCatalog: List<String> =
            (DefaultActions + ActionExtras + DefaultTransport).distinct()

        val SeekStyles: List<String> = listOf("WAVEFORM", "LINE", "BARS", "DOTS", "STEPS", "WAVY")
        val TransportStyles: List<String> = listOf("ARC", "CLASSIC")
        val FavoriteStyles: List<String> = listOf("THUMBS_UP", "HEART")

        /** The six lyrics glyph treatments offered in the Looks card. */
        val LyricsIconStyles: List<String> = listOf(
            "BARS",
            "LINES_NOTE",
            "LINES_NOTE_OUTLINE",
            "NOTE_LYRICS",
            "NOTE",
            "LINES_NOTE_BLACK",
        )

        val DownloadIconStyles: List<String> = listOf(
            "GREEN",
            "BLUE",
            "BLUE_OUTLINE",
            "BLUE_RED",
            "BLACK",
        )

        val PlaylistIconStyles: List<String> = listOf(
            "NOTE",
            "GREEN_NOTE",
            "SPLIT_PLUS",
            "WHITE_PLUS",
            "BLUE_PLUS",
            "BLACK_PLUS",
            "OUTLINE_PLUS",
        )

        val MoreIconStyles: List<String> = listOf(
            "RING_BLUE",
            "BLUE_RING",
            "OUTLINE",
            "BLACK",
            "BLUE",
        )
    }
}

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
