package com.dubtonic.app.feature.sync

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.data.sync.SyncCoordinator
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.LocalPillTransparency
import com.dubtonic.app.ui.chrome.backgroundAlpha
import com.dubtonic.app.ui.chrome.pillBlur
import com.dubtonic.app.ui.chrome.pillOpacity
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

@HiltViewModel
class SyncStatusViewModel @Inject constructor(
    coordinator: SyncCoordinator,
) : ViewModel() {
    val state: StateFlow<SyncCoordinator.SyncState> = coordinator.state
}

/** Floating sync status, drawn above every screen so it follows the user. */
@Composable
fun SyncStatusBanner(modifier: Modifier = Modifier) {
    val viewModel: SyncStatusViewModel = hiltViewModel()
    val status by viewModel.state.collectAsStateWithLifecycle()
    val chrome = LocalChrome.current
    AnimatedVisibility(
        visible = status.message != null,
        modifier = modifier,
        enter = fadeIn(),
        exit = fadeOut(),
    ) {
        Row(
            modifier = Modifier
                .clip(CircleShape)
                .pillBlur()
                // Sync status must stay readable on every screen, so this fill is opaque and
                // ignores the Pill transparency setting.
                .background(chrome.ink.copy(alpha = 0.10f).compositeOver(chrome.base))
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (status.running) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = chrome.accent,
                )
            }
            Text(
                text = status.message.orEmpty(),
                color = chrome.ink,
                style = MaterialTheme.typography.labelMedium,
                fontFamily = FontFamily.Monospace,
            )
        }
    }
}
