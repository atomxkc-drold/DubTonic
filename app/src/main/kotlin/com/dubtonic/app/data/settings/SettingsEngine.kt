package com.dubtonic.app.data.settings

import com.dubtonic.app.domain.settings.AppListCategory
import com.dubtonic.app.domain.settings.AppListLayout
import com.dubtonic.app.domain.settings.AppSettings
import com.dubtonic.app.domain.settings.AudioCodec
import com.dubtonic.app.domain.settings.BufferProfile
import com.dubtonic.app.domain.settings.CacheSettings
import com.dubtonic.app.domain.settings.DefaultEqualizerBands
import com.dubtonic.app.domain.settings.DownloadAudioSettings
import com.dubtonic.app.domain.settings.EqualizerBand
import com.dubtonic.app.domain.settings.HomeShelfMode
import com.dubtonic.app.domain.settings.HomeShelfOrder
import com.dubtonic.app.domain.settings.LibrarySettings
import com.dubtonic.app.domain.settings.ListLayoutSettings
import com.dubtonic.app.domain.settings.NetworkSettings
import com.dubtonic.app.domain.settings.PlaybackSettings
import com.dubtonic.app.domain.settings.ReplayGainMode
import com.dubtonic.app.domain.settings.SavedBackdrop
import com.dubtonic.app.domain.settings.ScrollBlurMode
import com.dubtonic.app.domain.settings.SettingsSectionKeys
import com.dubtonic.app.domain.settings.ThemePreset
import com.dubtonic.app.domain.settings.TranscodeProfile
import com.dubtonic.app.domain.settings.UiSettings
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/**
 * Single place that turns arbitrary persisted JSON into a safe settings object.
 * Every boundary value is clamped here, so downstream code never re-validates.
 */
object SettingsEngine {

    /** History cap: 24 screen-sized JPEGs stay small enough for a phone's app storage. */
    private const val MAX_SAVED_BACKDROPS = 24

    val json: Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        coerceInputValues = true
        explicitNulls = false
    }

    fun decode(raw: String?): AppSettings {
        if (raw.isNullOrBlank()) return AppSettings()
        return try {
            normalize(migrate(json.decodeFromString(AppSettings.serializer(), raw)))
        } catch (_: SerializationException) {
            AppSettings()
        } catch (_: IllegalArgumentException) {
            AppSettings()
        }
    }

    /**
     * One-time migrations keyed by [AppSettings.schemaVersion].
     *
     * v2 persisted OPUS as the cellular transcode default. OPUS transcoding on some
     * Subsonic-compatible servers returns audio at the wrong sample rate (chipmunk
     * playback) for a subset of source files, so existing installs fall back to MP3.
     */
    private fun migrate(settings: AppSettings): AppSettings {
        if (settings.schemaVersion >= AppSettings.CURRENT_SCHEMA_VERSION) return settings
        var migrated = settings
        if (migrated.schemaVersion < 3) {
            migrated = migrated.copy(
                network = migrated.network.copy(
                    cellularTranscode = migrated.network.cellularTranscode.withCodecFallback(),
                    wifiTranscode = migrated.network.wifiTranscode.withCodecFallback(),
                ),
            )
        }
        // v6 replaces the scroll blur switch with the Off / Motion / Sticky choice.
        if (migrated.schemaVersion < 6) {
            migrated = migrated.copy(
                ui = migrated.ui.copy(
                    scrollBlurMode = if (migrated.ui.scrollMotionBlur) {
                        ScrollBlurMode.MOTION
                    } else {
                        ScrollBlurMode.OFF
                    },
                ),
            )
        }
        // v7 adds the welcome screen. Anyone with an older settings file has already used
        // the app, so only a fresh install (no file at all) starts at the welcome screen.
        if (migrated.schemaVersion < 7) {
            migrated = migrated.copy(onboardingCompleted = true)
        }
        return migrated
    }

    private fun TranscodeProfile.withCodecFallback(): TranscodeProfile =
        if (codec == AudioCodec.OPUS) copy(codec = AudioCodec.MP3) else this

    fun encode(settings: AppSettings): String =
        json.encodeToString(AppSettings.serializer(), normalize(settings))

    fun normalize(settings: AppSettings): AppSettings = settings.copy(
        schemaVersion = AppSettings.CURRENT_SCHEMA_VERSION,
        playback = settings.playback.normalized(),
        ui = settings.ui.normalized(),
        library = settings.library.normalized(),
        cache = settings.cache.normalized(),
        network = settings.network.normalized(),
        downloads = settings.downloads.normalized(),
        nowPlayingLayout = settings.nowPlayingLayout.normalized(),
        youtube = settings.youtube.copy(
            downloadApps = settings.youtube.downloadApps
                .filter { it.isNotBlank() }
                .distinct()
                .take(12),
            pinnedPlaylists = settings.youtube.pinnedPlaylists
                .filter { it.isNotBlank() }
                .distinct()
                .take(5),
        ),
        hints = settings.hints.copy(
            visitedScreens = settings.hints.visitedScreens
                .filter { it.isNotBlank() }
                .distinct()
                .take(64),
        ),
        streamLinks = settings.streamLinks.copy(
            customLinks = settings.streamLinks.customLinks
                .filter { it.id.isNotBlank() && it.label.isNotBlank() && it.target.isNotBlank() }
                .distinctBy { it.id }
                .take(30)
                .map { link ->
                    link.copy(
                        label = link.label.trim().take(48),
                        target = link.target.trim().take(2_048),
                        iconPath = link.iconPath?.trim()?.take(512)?.takeIf { it.isNotBlank() },
                    )
                },
        ),
    )

    private fun PlaybackSettings.normalized(): PlaybackSettings = copy(
        wifiBuffer = wifiBuffer.normalized(),
        cellularBuffer = cellularBuffer.normalized(),
        crossfadeMs = crossfadeMs.coerceIn(0, 15_000),
        replayGain = replayGain.copy(
            preampDb = replayGain.preampDb.finite(0f).coerceIn(-15f, 15f),
            mode = if (replayGain.enabled) replayGain.mode else ReplayGainMode.OFF,
        ),
        equalizer = equalizer.copy(
            preampDb = equalizer.preampDb.finite(0f).coerceIn(-12f, 12f),
            bands = equalizer.bands
                .ifEmpty { DefaultEqualizerBands }
                .take(16)
                .map { it.normalized() },
        ),
    )

    private fun BufferProfile.normalized(): BufferProfile {
        val safeMin = minBufferMs.coerceIn(1_000L, 600_000L)
        return copy(
            targetBufferMb = targetBufferMb.coerceIn(8, 512),
            minBufferMs = safeMin,
            maxBufferMs = maxBufferMs.coerceIn(safeMin, 1_800_000L),
            bufferForPlaybackMs = bufferForPlaybackMs.coerceIn(250L, safeMin),
            bufferForPlaybackAfterRebufferMs =
                bufferForPlaybackAfterRebufferMs.coerceIn(250L, safeMin),
            backBufferMs = backBufferMs.coerceIn(0L, 120_000L),
        )
    }

    private fun EqualizerBand.normalized(): EqualizerBand = copy(
        frequencyHz = frequencyHz.finite(1_000f).coerceIn(20f, 20_000f),
        gainDb = gainDb.finite(0f).coerceIn(-12f, 12f),
        q = q.finite(1.41f).coerceIn(0.1f, 10f),
    )

    private val THEME_MODES = setOf("SYSTEM", "LIGHT", "DARK")

    private fun UiSettings.normalized(): UiSettings {
        val presets = themePresets.takeLast(24).map { it.normalized() }
        val backdrops = albumBackdrops
            .filter { it.id.isNotBlank() && it.backdropFile.isNotBlank() }
            .distinctBy { it.id }
            .takeLast(MAX_SAVED_BACKDROPS)
            .map { it.normalized() }
        return copy(
        themeMode = themeMode.uppercase().takeIf { it in THEME_MODES } ?: "SYSTEM",
        blurRadiusDp = blurRadiusDp.coerceIn(0, 100),
        glassAlpha = glassAlpha.finite(0.18f).coerceIn(0f, 1f),
        pillTransparency = pillTransparency.finite(0.35f).coerceIn(0f, 0.9f),
        pillBlurDp = pillBlurDp.coerceIn(0, 40),
        animationScale = animationScale.finite(1f).coerceIn(0.25f, 2f),
        uiScale = uiScale.finite(1f).coerceIn(0.80f, 1.20f),
        customBackgroundPath = customBackgroundPath
            ?.trim()
            ?.take(512)
            ?.takeIf { it.isNotBlank() },
        customBackgroundTint = customBackgroundTint.finite(0.22f).coerceIn(0f, 0.85f),
        motionBlurIntensity = motionBlurIntensity.coerceIn(0, 100),
        tintIntensity = tintIntensity.finite(1f).coerceIn(0f, 1f),
        backdropBlurRadiusDp = backdropBlurRadiusDp.coerceIn(0, 100),
        shadowScale = shadowScale.finite(1f).coerceIn(0f, 2f),
        pulseStrength = pulseStrength.finite(0.7f).coerceIn(0f, 1f),
        titleTransparency = titleTransparency.finite(0f).coerceIn(0f, 0.9f),
        subtitleTransparency = subtitleTransparency.finite(0f).coerceIn(0f, 0.9f),
        backgroundTransparency = backgroundTransparency.finite(0f).coerceIn(0f, 0.9f),
        lightBackgroundWhite = lightBackgroundWhite.finite(0f).coerceIn(0f, 1f),
        searchHistory = searchHistory
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(12),
        ringSpinSensitivity = ringSpinSensitivity.finite(1f).coerceIn(0f, 2f),
        // scrollMotionBlur is legacy; keep it in step so an older build reading this
        // file still sees a sensible switch value.
        scrollMotionBlur = scrollBlurMode == ScrollBlurMode.MOTION,
        homeShelfOrder = homeShelfOrder.normalized(),
        homeShelfModes = homeShelfModes.normalized(),
        listLayouts = listLayouts.normalized(),
        collapsedSettingsSections = collapsedSettingsSections
            .filter { it in SettingsSectionKeys.All }
            .distinct(),
        themePresets = presets,
        albumBackdrops = backdrops,
        appBackdropId = appBackdropId?.takeIf { id -> backdrops.any { it.id == id } },
        forcedPalette = forcedPalette?.let { palette ->
            palette.copy(accents = palette.accents.take(8))
        },
        appliedThemePresetId = appliedThemePresetId?.takeIf { id -> presets.any { it.id == id } },
        )
    }

    /** Clamps a saved preset to the same ranges the live controls use. */
    private fun ThemePreset.normalized(): ThemePreset = copy(
        name = name.trim().take(48).ifBlank { "Saved theme" },
        tintIntensity = tintIntensity.finite(1f).coerceIn(0f, 1f),
        pillTransparency = pillTransparency.finite(0.35f).coerceIn(0f, 0.9f),
        pillBlurDp = pillBlurDp.coerceIn(0, 40),
        blurRadiusDp = blurRadiusDp.coerceIn(0, 100),
        backdropBlurRadiusDp = backdropBlurRadiusDp.coerceIn(0, 100),
        glassAlpha = glassAlpha.finite(0.18f).coerceIn(0f, 1f),
        animationScale = animationScale.finite(1f).coerceIn(0.25f, 2f),
        motionBlurIntensity = motionBlurIntensity.coerceIn(0, 100),
        nowPlayingArtSize = nowPlayingArtSize.coerceIn(0, 2),
        colors = colors?.let { it.copy(accents = it.accents.take(8)) },
    )

    /** Keeps a saved backdrop row readable and its file names inside the app folder. */
    private fun SavedBackdrop.normalized(): SavedBackdrop = copy(
        artist = artist.trim().take(80),
        album = album.trim().take(80),
        title = title.trim().take(80),
        backdropFile = backdropFile.substringAfterLast('/').take(120),
        artFile = artFile?.substringAfterLast('/')?.take(120)?.takeIf { it.isNotBlank() },
    )

    /**
     * The pill order is user data, so a hand-edited or older file must not be able to break it:
     * unknown ids are dropped, missing ones are appended, and duplicates collapse to one.
     */
    private fun List<String>.normalized(): List<String> {
        val known = HomeShelfOrder.Default.toSet()
        val kept = filter { it in known }.distinct()
        return if (kept.size == known.size) kept else kept + HomeShelfOrder.Default.filterNot { it in kept }
    }

    private fun Map<String, String>.normalized(): Map<String, String> {
        val known = HomeShelfOrder.Default.toSet()
        val modes = HomeShelfMode.entries.map { it.name }.toSet()
        return keys.filter { it in known }
            .map { key -> key to (get(key)?.takeIf { it in modes } ?: HomeShelfMode.GRID.name) }
            .toMap()
    }

    /** Keeps only real list categories with real layout ids, and grid edges 2..4. */
    private fun ListLayoutSettings.normalized(): ListLayoutSettings {
        val categories = AppListCategory.All.map { it.key }.toSet()
        val layoutIds = AppListLayout.All.map { it.key }.toSet()
        return ListLayoutSettings(
            layouts = layouts
                .filterKeys { it in categories }
                .mapValues { (_, value) -> value.trim().lowercase() }
                .filterValues { it in layoutIds },
            gridColumns = gridColumns
                .filterKeys { it in categories }
                .mapValues { (_, value) ->
                    value.coerceIn(
                        ListLayoutSettings.MIN_GRID_COLUMNS,
                        ListLayoutSettings.MAX_GRID_COLUMNS,
                    )
                },
        )
    }

    private fun LibrarySettings.normalized(): LibrarySettings = copy(
        syncIntervalMinutes = syncIntervalMinutes.coerceIn(15, 10_080),
        musicFolderIds = musicFolderIds
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
            .take(32),
        hiddenTrackKeys = hiddenTrackKeys
            .filter { it.isNotBlank() }
            .distinct()
            .take(10_000)
            .toSet(),
    )

    private fun CacheSettings.normalized(): CacheSettings = copy(
        imageDiskMb = imageDiskMb.coerceIn(64, 8_192),
        imageMemoryPercent = imageMemoryPercent.coerceIn(5, 50),
        audioCacheMb = audioCacheMb.coerceIn(128, 32_768),
        maxAgeDays = maxAgeDays.coerceIn(1, 365),
    )

    private fun NetworkSettings.normalized(): NetworkSettings = copy(
        wifiTranscode = wifiTranscode.normalized(),
        cellularTranscode = cellularTranscode.normalized(),
    )

    private fun TranscodeProfile.normalized(): TranscodeProfile = copy(
        enabled = enabled && codec != AudioCodec.ORIGINAL,
        // FLAC and Original take no cap; lossy codecs get their own sane band.
        maxBitrateKbps = codec.coerceBitrate(maxBitrateKbps),
    )

    private fun DownloadAudioSettings.normalized(): DownloadAudioSettings = copy(
        convert = convert && codec != AudioCodec.ORIGINAL,
        bitrateKbps = codec.coerceBitrate(bitrateKbps),
        sampleRateHz = DownloadAudioSettings.coerceSampleRate(codec, sampleRateHz),
        channels = channels.coerceIn(0, 2),
        bitDepth = DownloadAudioSettings.coerceBitDepth(codec, bitDepth),
    )

    private fun Float.finite(fallback: Float): Float = if (isFinite()) this else fallback
}
