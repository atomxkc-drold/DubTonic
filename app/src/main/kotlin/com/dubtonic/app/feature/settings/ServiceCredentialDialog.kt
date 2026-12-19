package com.dubtonic.app.feature.settings

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dubtonic.app.ui.chrome.ChromeTextField
import com.dubtonic.app.ui.chrome.LocalChrome

/** One external service whose credential is typed by hand. */
enum class CredentialTarget(
    val key: String,
    val title: String,
    val fieldLabel: String,
    val linkLabel: String,
    val url: String,
) {
    LASTFM(
        key = "lastfm",
        title = "Last.fm",
        fieldLabel = "API KEY",
        linkLabel = "Get a Last.fm API key",
        url = "https://www.last.fm/api/account/create",
    ),
    AUDIODB(
        key = "audiodb",
        title = "TheAudioDB",
        fieldLabel = "API KEY",
        linkLabel = "Request a TheAudioDB key",
        url = "https://www.theaudiodb.com/api_guide.php",
    ),
    LISTENBRAINZ(
        key = "listenbrainz",
        title = "ListenBrainz",
        fieldLabel = "TOKEN",
        linkLabel = "Get your ListenBrainz token",
        url = "https://listenbrainz.org/settings/",
    ),
}

/**
 * Long-press sheet for one service: a monospaced blue link straight to the page that issues
 * the credential, then the field itself. Saving writes it into settings.
 */
@Composable
fun ServiceCredentialDialog(
    target: CredentialTarget,
    current: String,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit,
) {
    val chrome = LocalChrome.current
    val context = LocalContext.current
    var value by remember(target) { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = chrome.base,
        titleContentColor = chrome.ink,
        textContentColor = chrome.muted,
        title = {
            Text(
                text = target.title,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(
                modifier = Modifier.imePadding(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = "Paste your ${target.fieldLabel.lowercase()} here.",
                    style = MaterialTheme.typography.bodySmall,
                    color = chrome.muted,
                )
                Text(
                    text = target.linkLabel,
                    color = Color(0xFF1A73E8),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(Intent.ACTION_VIEW, Uri.parse(target.url)),
                                )
                            }
                        }
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                )
                ChromeTextField(
                    value = value,
                    onValueChange = { value = it.trim() },
                    label = target.fieldLabel,
                    placeholder = target.fieldLabel,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onSave(value.trim())
                    onDismiss()
                },
            ) {
                Text("Save", color = chrome.accent)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = chrome.muted)
            }
        },
    )
}
