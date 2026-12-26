package com.dubtonic.app.feature.playlist

import androidx.activity.compose.BackHandler

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.dubtonic.app.R
import com.dubtonic.app.ui.chrome.ChromeBackdrop
import com.dubtonic.app.ui.chrome.ChromeTopBar
import com.dubtonic.app.ui.chrome.LocalChrome

@Composable
fun NewPlaylistScreen(
    onBack: () -> Unit,
    onCreated: (String) -> Unit,
    viewModel: NewPlaylistViewModel = hiltViewModel(),
) {
    BackHandler { onBack() }
    val chrome = LocalChrome.current
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val saving by viewModel.saving.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    var sheetOpen by remember { mutableStateOf(true) }

    Box(Modifier.fillMaxSize().background(chrome.base)) {
        ChromeBackdrop(
            modifier = Modifier.fillMaxSize(),
            blurRadiusDp = 34,
            reducedMotion = false,
        )
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            ChromeTopBar(
                title = stringResource(R.string.playlist_create_title),
                kicker = stringResource(R.string.playlist_new),
                onBack = onBack,
            )
            Spacer(Modifier.height(28.dp))
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PlaylistArt(
                    coverUris = emptyList(),
                    modifier = Modifier.size(180.dp),
                    shape = RoundedCornerShape(28.dp),
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    text = stringResource(R.string.playlist_create_title),
                    color = chrome.ink,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.playlist_empty_hint),
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }

        if (saving) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(chrome.base.copy(alpha = 0.55f)),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = chrome.accent)
            }
        }

        message?.let { text ->
            Text(
                text = text,
                color = chrome.accent,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(24.dp),
            )
        }
    }

    if (sheetOpen) {
        CreatePlaylistSheet(
            genres = genres,
            serverAvailable = viewModel.serverAvailable,
            initial = null,
            initialCoverPath = null,
            collageUris = emptyList(),
            onDismiss = {
                sheetOpen = false
                onBack()
            },
            onConfirm = { draft ->
                sheetOpen = false
                viewModel.create(draft) { id -> onCreated(id) }
            },
        )
    }
}
