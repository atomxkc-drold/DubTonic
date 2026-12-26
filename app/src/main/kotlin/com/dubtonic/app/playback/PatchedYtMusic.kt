package com.dubtonic.app.playback

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.service.notification.NotificationListenerService

/**
 * Helpers around the PatchLab / Morphe patched YouTube Music build. The patched app keeps
 * its own ad-free player and publishes a normal Android MediaSession, so DubTonic can hand
 * a song over to it and then mirror/control that session from the in-app player UI.
 */
object PatchedYtMusic {
    /** Package names tried, most specific patched clone first. */
    val PACKAGES: List<String> = listOf(
        "app.patchlab.android.apps.youtube.music",
        "com.google.android.apps.youtube.music",
    )

    fun installedPackage(context: Context): String? = PACKAGES.firstOrNull { pkg ->
        runCatching { context.packageManager.getPackageInfo(pkg, 0) }
            .isSuccess
    }

    fun hasSessionAccess(context: Context): Boolean {
        val component = ComponentName(context, PatchedYtMusicSessionService::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            context.getSystemService(NotificationManager::class.java)
                ?.isNotificationListenerAccessGranted(component) == true
        } else {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ).orEmpty()
            enabled.split(':').any { it.contains(context.packageName) }
        }
    }

    /** Opens the deep link that starts [videoId] in the patched YouTube Music app. */
    fun play(context: Context, videoId: String, packageName: String): Boolean {
        if (videoId.isBlank()) return false
        val intent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("https://music.youtube.com/watch?v=$videoId"),
        ).apply {
            setPackage(packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    /** Opens the patched YouTube Music app's own UI from inside DubTonic. */
    fun launchApp(context: Context): Boolean {
        val pkg = installedPackage(context) ?: return false
        val intent = context.packageManager.getLaunchIntentForPackage(pkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        return runCatching {
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openSessionAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}

/**
 * Empty notification listener: its only job is to give DubTonic a component that the user
 * can enable in "Notification access", which is what Android requires before an app may
 * read the active MediaSession tokens of another player.
 */
class PatchedYtMusicSessionService : NotificationListenerService()
