package com.dubtonic.app.feature.playlist

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dubtonic.app.core.model.Playlist
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.icons.PlayerIcons
import java.io.File

/**
 * A playlist cover: the chosen image when present, otherwise a collage of up to four
 * album covers. With no entries it falls back to the DubTonic mark on a translucent tile.
 */
@Composable
fun PlaylistArt(
    coverUris: List<Uri>,
    customCoverPath: String? = null,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
    fallbackColor: Color? = null,
    iconTint: Color? = null,
) {
    val chrome = LocalChrome.current
    val fill = fallbackColor ?: chrome.ink.copy(alpha = 0.08f)
    val tint = iconTint ?: chrome.ink.copy(alpha = 0.5f)
    val covers = coverUris.take(4)

    Box(
        modifier = modifier
            .clip(shape)
            .background(fill),
        contentAlignment = Alignment.Center,
    ) {
        when {
            !customCoverPath.isNullOrBlank() -> AsyncImage(
                model = File(customCoverPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )

            covers.isEmpty() -> Icon(
                imageVector = PlayerIcons.DubTonic,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.fillMaxSize(0.42f),
            )

            covers.size == 1 -> ArtCell(covers[0], Modifier.fillMaxSize())

            covers.size == 2 -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ArtCell(covers[0], Modifier.weight(1f).fillMaxSize())
                ArtCell(covers[1], Modifier.weight(1f).fillMaxSize())
            }

            covers.size == 3 -> Row(
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                ArtCell(covers[0], Modifier.weight(1f).fillMaxSize())
                Column(
                    modifier = Modifier.weight(1f).fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ArtCell(covers[1], Modifier.weight(1f).fillMaxWidth())
                    ArtCell(covers[2], Modifier.weight(1f).fillMaxWidth())
                }
            }

            else -> Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ArtCell(covers[0], Modifier.weight(1f).fillMaxSize())
                    ArtCell(covers[1], Modifier.weight(1f).fillMaxSize())
                }
                Row(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    ArtCell(covers[2], Modifier.weight(1f).fillMaxSize())
                    ArtCell(covers[3], Modifier.weight(1f).fillMaxSize())
                }
            }
        }
    }
}

@Composable
private fun ArtCell(uri: Uri, modifier: Modifier) {
    Box(modifier = modifier) {
        AsyncImage(
            model = uri,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
fun PlaylistArt(
    playlist: Playlist,
    coverUris: List<Uri>,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(16.dp),
) {
    PlaylistArt(
        coverUris = coverUris,
        customCoverPath = playlist.coverImagePath,
        modifier = modifier,
        shape = shape,
    )
}
