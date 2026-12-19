package com.dubtonic.app.feature.playlist

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.dubtonic.app.R
import com.dubtonic.app.ui.chrome.ChromeChip
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.chrome.chromeFieldColors

/** Values collected by the create/edit playlist form. */
data class PlaylistDraft(
    val name: String,
    val genre: String?,
    val autofill: Boolean,
    val maxSongs: Int,
    val coverUri: Uri? = null,
    val clearCover: Boolean = false,
    val pushToServer: Boolean = false,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CreatePlaylistSheet(
    genres: List<String>,
    serverAvailable: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (PlaylistDraft) -> Unit,
    initial: PlaylistDraft? = null,
    initialCoverPath: String? = null,
    collageUris: List<Uri> = emptyList(),
) {
    val chrome = LocalChrome.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val handle = chrome.ink.copy(alpha = 0.22f)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        contentColor = chrome.ink,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                Modifier
                    .padding(top = 10.dp, bottom = 4.dp)
                    .width(38.dp)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(handle),
            )
        },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 640.dp)
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(chrome.base.copy(alpha = 0.98f))
                .navigationBarsPadding(),
        ) {
            CreatePlaylistForm(
                genres = genres,
                serverAvailable = serverAvailable,
                initial = initial,
                initialCoverPath = initialCoverPath,
                collageUris = collageUris,
                onCancel = onDismiss,
                onConfirm = onConfirm,
            )
        }
    }
}

/** The form itself, also used inside the add-to-playlist sheet. */
@Composable
fun CreatePlaylistForm(
    genres: List<String>,
    serverAvailable: Boolean,
    onCancel: () -> Unit,
    onConfirm: (PlaylistDraft) -> Unit,
    initial: PlaylistDraft? = null,
    initialCoverPath: String? = null,
    collageUris: List<Uri> = emptyList(),
) {
    val chrome = LocalChrome.current
    val editing = initial != null
    var title by remember(initial) { mutableStateOf(initial?.name.orEmpty()) }
    var genre by remember(initial) { mutableStateOf(initial?.genre) }
    var autofill by remember(initial) { mutableStateOf(initial?.autofill ?: false) }
    var maxInput by remember(initial) {
        mutableStateOf(
            initial?.maxSongs?.takeIf { it > 0 }?.toString()
                ?: if (initial == null) "100" else ""
        )
    }
    var push by remember(initial) { mutableStateOf(initial?.pushToServer ?: false) }
    var selectedCover by remember { mutableStateOf<Uri?>(null) }
    var clearCover by remember { mutableStateOf(false) }
    var genreMenuOpen by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedCover = uri
            clearCover = false
        }
    }

    val maxSongs = maxInput.filter(Char::isDigit).toIntOrNull() ?: 0
    val canSave = title.isNotBlank()
    val allGenres = stringResource(R.string.playlist_all_genres)

    Column(
        Modifier
            .fillMaxWidth()
            .imePadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = stringResource(
                if (editing) R.string.playlist_edit_title else R.string.playlist_create_title
            ),
            color = chrome.ink,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
        )

        OutlinedTextField(
            value = title,
            onValueChange = { if (it.length <= 60) title = it },
            label = { Text(stringResource(R.string.playlist_name)) },
            placeholder = { Text(stringResource(R.string.playlist_name_hint)) },
            singleLine = true,
            colors = chromeFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FormLabel(stringResource(R.string.playlist_genre))
            Box {
                ChromeChip(
                    label = genre ?: allGenres,
                    selected = true,
                    onClick = { genreMenuOpen = true },
                    modifier = Modifier.fillMaxWidth(),
                )
                DropdownMenu(
                    expanded = genreMenuOpen,
                    onDismissRequest = { genreMenuOpen = false },
                    containerColor = chrome.base,
                    shape = RoundedCornerShape(18.dp),
                    shadowElevation = 12.dp,
                ) {
                    DropdownMenuItem(
                        text = { Text(allGenres, color = chrome.ink) },
                        onClick = {
                            genre = null
                            genreMenuOpen = false
                        },
                    )
                    genres.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = option,
                                    color = chrome.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            onClick = {
                                genre = option
                                genreMenuOpen = false
                            },
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                FormLabel(stringResource(R.string.playlist_autofill))
                Text(
                    text = stringResource(R.string.playlist_autofill_hint),
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Switch(
                checked = autofill && maxSongs > 0,
                onCheckedChange = { autofill = it },
                enabled = maxSongs > 0,
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF0B0F0E),
                    checkedTrackColor = chrome.accent,
                    uncheckedThumbColor = chrome.muted,
                    uncheckedTrackColor = chrome.ink.copy(alpha = 0.16f),
                ),
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            FormLabel(stringResource(R.string.playlist_max_songs))
            OutlinedTextField(
                value = maxInput,
                onValueChange = { value ->
                    maxInput = value.filter(Char::isDigit).take(5)
                },
                placeholder = { Text(stringResource(R.string.playlist_max_hint)) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                colors = chromeFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(25, 50, 100, 0).forEach { preset ->
                    ChromeChip(
                        label = if (preset == 0) "∞" else preset.toString(),
                        selected = maxSongs == preset,
                        onClick = {
                            maxInput = if (preset == 0) "" else preset.toString()
                        },
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FormLabel(stringResource(R.string.playlist_cover))
            Row(verticalAlignment = Alignment.CenterVertically) {
                val previewSelected = selectedCover
                Box(Modifier.size(96.dp)) {
                    if (previewSelected != null) {
                        AsyncImage(
                            model = previewSelected,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(RoundedCornerShape(18.dp)),
                        )
                    } else {
                        PlaylistArt(
                            coverUris = collageUris,
                            customCoverPath = if (clearCover) null else initialCoverPath,
                            modifier = Modifier.size(96.dp),
                            shape = RoundedCornerShape(18.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChromeChip(
                        label = stringResource(R.string.playlist_choose_cover),
                        selected = false,
                        onClick = {
                            picker.launch(
                                PickVisualMediaRequest(
                                    ActivityResultContracts.PickVisualMedia.ImageOnly
                                )
                            )
                        },
                    )
                    if (selectedCover != null || (!clearCover && !initialCoverPath.isNullOrBlank())) {
                        ChromeChip(
                            label = stringResource(R.string.playlist_use_collage),
                            selected = false,
                            onClick = {
                                selectedCover = null
                                clearCover = true
                            },
                        )
                    }
                }
            }
        }

        if (serverAvailable) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    FormLabel(
                        stringResource(
                            if (editing) R.string.playlist_push else R.string.playlist_push_server
                        )
                    )
                    Text(
                        text = stringResource(R.string.playlist_push_hint),
                        color = chrome.muted,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Switch(
                    checked = push,
                    onCheckedChange = { push = it },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF0B0F0E),
                        checkedTrackColor = chrome.accent,
                        uncheckedThumbColor = chrome.muted,
                        uncheckedTrackColor = chrome.ink.copy(alpha = 0.16f),
                    ),
                )
            }
        }

        if (autofill && maxSongs == 0) {
            Text(
                text = stringResource(R.string.playlist_limit_hint),
                color = chrome.accent,
                style = MaterialTheme.typography.bodySmall,
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChromeChip(
                label = stringResource(R.string.playlist_cancel),
                selected = false,
                onClick = onCancel,
            )
            SpringPill(
                label = stringResource(
                    if (editing) R.string.playlist_save else R.string.playlist_create
                ),
                enabled = canSave,
                modifier = Modifier.weight(1f),
            ) {
                onConfirm(
                    PlaylistDraft(
                        name = title.trim(),
                        genre = genre,
                        autofill = autofill && maxSongs > 0,
                        maxSongs = maxSongs,
                        coverUri = selectedCover,
                        clearCover = clearCover,
                        pushToServer = push,
                    )
                )
            }
        }

        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun FormLabel(text: String) {
    val chrome = LocalChrome.current
    Text(
        text = text,
        color = chrome.ink.copy(alpha = 0.72f),
        style = MaterialTheme.typography.labelLarge,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
    )
}

@Composable
fun SpringPill(
    label: String,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val chrome = LocalChrome.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 650f),
        label = "playlistPillPress",
    )
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (enabled) chrome.accent else chrome.ink.copy(alpha = 0.10f))
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Add,
                contentDescription = null,
                tint = if (enabled) Color(0xFF0B0F0E) else chrome.muted,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = label.uppercase(),
                color = if (enabled) Color(0xFF0B0F0E) else chrome.muted,
                style = MaterialTheme.typography.labelLarge,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}
