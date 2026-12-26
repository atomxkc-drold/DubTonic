package com.dubtonic.app.feature.youtube

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.MatteHeaderPill
import com.dubtonic.app.ui.components.MatteIconPill
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.YouTubePlayer
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.listeners.AbstractYouTubePlayerListener
import com.pierfrancescosoffritti.androidyoutubeplayer.core.player.views.YouTubePlayerView

private class VideoPlayerHolder {
    var view: YouTubePlayerView? = null
    var player: YouTubePlayer? = null
    var loadedVideoId: String? = null
}

/**
 * In-app YouTube IFrame player sheet. Uses the official YouTube IFrame Player API in a
 * WebView wrapper, so the video plays inside DubTonic; the normal queue/audio session is
 * left untouched.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YoutubeVideoPlayerSheet(
    videoId: String,
    title: String? = null,
    startSeconds: Float = 0f,
    onDismiss: () -> Unit,
) {
    val chrome = LocalChrome.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val holder = remember { VideoPlayerHolder() }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { holder.player?.pause() }
            runCatching { holder.view?.release() }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        contentColor = chrome.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MatteHeaderPill(text = "YOUTUBE", dark = chrome.dark)
                        MatteHeaderPill(text = "PLAYER", dark = chrome.dark)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = title?.takeIf { it.isNotBlank() } ?: "YouTube video",
                        color = chrome.ink,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                MatteIconPill(
                    icon = Icons.Filled.Close,
                    contentDescription = "Close YouTube player",
                    onClick = onDismiss,
                    size = 42.dp,
                    contentColor = chrome.ink,
                    dark = chrome.dark,
                )
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(androidx.compose.ui.graphics.Color.Black),
            ) {
                AndroidView(
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f),
                    factory = { context ->
                        val view = YouTubePlayerView(context)
                        holder.view = view
                        view.addYouTubePlayerListener(
                            object : AbstractYouTubePlayerListener() {
                                override fun onReady(youTubePlayer: YouTubePlayer) {
                                    holder.player = youTubePlayer
                                    holder.loadedVideoId = videoId
                                    youTubePlayer.loadVideo(videoId, startSeconds)
                                }
                            },
                        )
                        view
                    },
                    update = {
                        val player = holder.player
                        if (player != null && holder.loadedVideoId != videoId) {
                            holder.loadedVideoId = videoId
                            player.loadVideo(videoId, startSeconds)
                        }
                    },
                )
            }
            Text(
                text = "Powered by the YouTube IFrame Player API.",
                color = chrome.muted,
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}
