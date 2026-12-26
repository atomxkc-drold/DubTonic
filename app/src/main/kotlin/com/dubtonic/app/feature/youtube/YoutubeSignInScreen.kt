package com.dubtonic.app.feature.youtube

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.dubtonic.app.ui.chrome.LocalChrome
import com.dubtonic.app.ui.components.MatteHeaderPill
import com.dubtonic.app.ui.components.MatteIconPill
import java.util.concurrent.atomic.AtomicBoolean

private const val SIGN_IN_URL =
    "https://accounts.google.com/ServiceLogin?ltmpl=music&service=youtube&passive=true" +
        "&continue=https%3A%2F%2Fwww.youtube.com%2Fsignin%3Faction_handle_signin%3Dtrue" +
        "%26next%3Dhttps%253A%252F%252Fmusic.youtube.com%252F"

/**
 * Embedded Google sign-in for YouTube Music. Loads the same web sign-in flow as
 * music.youtube.com in a WebView, then hands the resulting music.youtube.com cookie header
 * to the existing validation/storage path (SAPISID stays in EncryptedSharedPreferences).
 * A paste-cookies fallback stays available in the header.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun YoutubeSignInScreen(
    onDismiss: () -> Unit,
    onSignedIn: (String) -> Unit,
    onPasteInstead: () -> Unit,
) {
    val chrome = LocalChrome.current
    var webView by remember { mutableStateOf<WebView?>(null) }
    val captured = remember { AtomicBoolean(false) }

    BackHandler {
        val view = webView
        if (view != null && view.canGoBack()) view.goBack() else onDismiss()
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { webView?.destroy() }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(chrome.base)
            .statusBarsPadding(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            MatteIconPill(
                icon = Icons.Filled.Close,
                contentDescription = "Close sign-in",
                onClick = onDismiss,
                size = 42.dp,
                contentColor = chrome.ink,
                dark = chrome.dark,
            )
            Column(Modifier.weight(1f)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MatteHeaderPill(text = "YOUTUBE MUSIC", dark = chrome.dark)
                    MatteHeaderPill(text = "SIGN IN", dark = chrome.dark)
                }
                Text(
                    text = "Sign in with your Google account",
                    color = chrome.ink,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            TextButton(onClick = onPasteInstead) {
                Text(
                    text = "Paste cookies",
                    color = chrome.accent,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(androidx.compose.ui.graphics.Color.White),
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    WebView(context).apply {
                        setBackgroundColor(AndroidColor.WHITE)
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.databaseEnabled = true
                        settings.setSupportZoom(true)
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.userAgentString =
                            "Mozilla/5.0 (Linux; Android 14; Pixel 7) AppleWebKit/537.36 " +
                                "(KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                        val cookieManager = CookieManager.getInstance()
                        cookieManager.setAcceptCookie(true)
                        cookieManager.setAcceptThirdPartyCookies(this, true)
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView, url: String?) {
                                val current = url.orEmpty()
                                if (!current.startsWith("https://music.youtube.com")) return
                                val raw = CookieManager.getInstance()
                                    .getCookie("https://music.youtube.com")
                                    .orEmpty()
                                if (raw.isBlank()) return
                                val signedIn = raw.contains("SAPISID=") ||
                                    raw.contains("__Secure-3PASID=")
                                if (signedIn && captured.compareAndSet(false, true)) {
                                    onSignedIn(raw)
                                }
                            }
                        }
                        webView = this
                        loadUrl(SIGN_IN_URL)
                    }
                },
            )
        }
    }
    }
}
