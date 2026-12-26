package com.dubtonic.app.feature.youtube

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.dubtonic.app.ui.chrome.LocalChrome
/**
 * Cookie-import dialog for YouTube Music. Extracted from [com.dubtonic.app.feature.settings.SettingsScreen]
 * so it can be shown directly from [YoutubeMusicScreen] without routing through Settings.
 */
@Composable
fun YoutubeCookiesDialog(
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val chrome = LocalChrome.current
    var raw by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Connect YouTube Music") },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Paste the cookie export from a signed-in music.youtube.com tab. " +
                        "It is validated against Google, then stored in encrypted preferences " +
                        "on this phone. The app never sees your password.",
                    color = chrome.muted,
                    style = MaterialTheme.typography.bodySmall,
                )
                OutlinedTextField(
                    value = raw,
                    onValueChange = { raw = it },
                    minLines = 5,
                    maxLines = 10,
                    placeholder = { Text("SAPISID=…; __Secure-3PSID=…") },
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = raw.isNotBlank(),
                onClick = { onSave(raw) },
            ) { Text("Connect") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
    )
}
