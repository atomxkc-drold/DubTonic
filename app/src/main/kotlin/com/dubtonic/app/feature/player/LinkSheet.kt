package com.dubtonic.app.feature.player

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage

private val SheetBase = Color(0xFF16171B)
private val SheetInk = Color.White
private val SheetMuted = Color.White.copy(alpha = 0.45f)

/**
 * "Go to" sheet opened by tapping the artist/album line on Now Playing.
 *
 * Two destinations side by side: the artist (round portrait) and the album (square cover),
 * matching how each is drawn everywhere else in the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackLinkSheet(
    artistName: String,
    albumName: String,
    artistArt: Uri?,
    albumArt: Uri?,
    canOpenArtist: Boolean,
    canOpenAlbum: Boolean,
    onDismiss: () -> Unit,
    onOpenArtist: () -> Unit,
    onOpenAlbum: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        contentColor = SheetInk,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(SheetInk.copy(alpha = 0.22f)),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .background(SheetBase, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                text = "GO TO",
                color = SheetMuted,
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.sp,
                modifier = Modifier.padding(start = 4.dp, bottom = 2.dp),
            )
            LinkRow(
                art = artistArt,
                title = artistName,
                caption = "ARTIST",
                shape = CircleShape,
                enabled = canOpenArtist,
                onClick = onOpenArtist,
            )
            LinkRow(
                art = albumArt,
                title = albumName,
                caption = "ALBUM",
                shape = RoundedCornerShape(16.dp),
                enabled = canOpenAlbum,
                onClick = onOpenAlbum,
            )
            Spacer(Modifier.height(6.dp))
        }
    }
}

@Composable
private fun LinkRow(
    art: Uri?,
    title: String,
    caption: String,
    shape: Shape,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val rowShape = RoundedCornerShape(22.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(rowShape)
            .background(SheetInk.copy(alpha = if (enabled) 0.07f else 0.03f))
            
            .clickable(enabled = enabled, onClick = onClick)
            .padding(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(54.dp)
                .clip(shape)
                .background(SheetInk.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            if (art != null) {
                AsyncImage(
                    model = art,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(shape),
                )
            } else {
                Text(
                    text = title.take(1).uppercase().ifBlank { "?" },
                    color = SheetInk.copy(alpha = 0.7f),
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = 12.dp),
        ) {
            Text(
                text = caption,
                color = SheetMuted,
                fontSize = 9.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
            )
            Text(
                text = title.ifBlank { "Unknown" },
                color = if (enabled) SheetInk else SheetInk.copy(alpha = 0.45f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
