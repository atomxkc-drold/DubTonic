package com.dubtonic.app.feature.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.feature.settings.EqualizerSheet

/**
 * Opens the matte equalizer sheet from anywhere the player is visible (mini player ring,
 * Now Playing ring). Shares the same settings flow and PlayerViewModel actions as Settings.
 */
@Composable
fun EqualizerHost(
    viewModel: PlayerViewModel,
    onDismiss: () -> Unit,
) {
    val appSettings by viewModel.appSettings.collectAsStateWithLifecycle()
    EqualizerSheet(
        settings = appSettings.playback.equalizer,
        onEnabledChange = viewModel::setEqualizerEnabled,
        onPreampChange = viewModel::setEqualizerPreamp,
        onBandsChange = viewModel::setEqualizerBands,
        onReset = viewModel::resetEqualizerBands,
        onDismiss = onDismiss,
        compatibilityBypass = appSettings.playback.audioCompatibilityMode,
    )
}
