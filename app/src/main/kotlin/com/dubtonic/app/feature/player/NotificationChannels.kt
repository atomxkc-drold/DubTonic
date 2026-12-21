package com.dubtonic.app.feature.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.dubtonic.app.MainActivity
import com.dubtonic.app.core.model.DownloadPhase
import com.dubtonic.app.core.model.DownloadProgress
import com.dubtonic.app.core.model.formatBytes
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * The app's own notification channels. Media3 owns the playback channel; downloads get a
 * silent, low-importance channel so a progress bar never makes a sound or pops the HUD.
 */
object NotificationChannels {
    const val DOWNLOAD_CHANNEL = "download_progress"

    const val DOWNLOAD_NOTIFICATION_ID = 1001

    private const val DOWNLOAD_CHANNEL_NAME = "Downloads"
    private const val DOWNLOAD_CHANNEL_DESCRIPTION = "Offline download progress"

    /** Safe to call more than once; Android ignores a channel that already exists. */
    fun ensureCreated(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(DOWNLOAD_CHANNEL) != null) return
        val channel = NotificationChannel(
            DOWNLOAD_CHANNEL,
            DOWNLOAD_CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = DOWNLOAD_CHANNEL_DESCRIPTION
            setShowBadge(false)
            enableVibration(false)
            setSound(null, null)
        }
        manager.createNotificationChannel(channel)
    }
}

/**
 * Posts (and clears) the download progress notification.
 *
 * This is the NotificationManager route rather than a second foreground service: the
 * download runs inside the repository's own coroutine, and a low-importance ongoing
 * notification already satisfies "live progress in the shade" without a second service
 * lifecycle to keep alive.
 */
@Singleton
class DownloadNotifier @Inject constructor(
    @ApplicationContext private val context: Context,
) {

    /** Throttled so a fast local server cannot spam the notification shade. */
    private var lastPercent = -1
    private var lastPostedAtMs = 0L

    fun show(progress: DownloadProgress, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force &&
            progress.percent == lastPercent &&
            now - lastPostedAtMs < MIN_INTERVAL_MS
        ) {
            return
        }
        lastPercent = progress.percent
        lastPostedAtMs = now
        post(progress)
    }

    fun complete(title: String) {
        reset()
        postTerminal(
            title = "Download complete",
            text = title,
            ongoing = false,
            autoCancel = true,
        )
    }

    fun fail(title: String, reason: String) {
        reset()
        postTerminal(
            title = "Download failed",
            text = "$title — $reason",
            ongoing = false,
            autoCancel = true,
        )
    }

    fun cancel() {
        reset()
        runCatching { NotificationManagerCompat.from(context).cancel(NotificationChannels.DOWNLOAD_NOTIFICATION_ID) }
    }

    private fun reset() {
        lastPercent = -1
        lastPostedAtMs = 0L
    }

    private fun post(progress: DownloadProgress) {
        NotificationChannels.ensureCreated(context)
        if (!canNotify()) return
        val builder = baseBuilder()
            .setContentTitle(progress.title.ifBlank { "Downloading" })
            .setContentText(
                when {
                    progress.phase == DownloadPhase.CONVERTING -> "Converting on device…"
                    progress.isDeterminate ->
                        "${progress.percent}% · ${formatBytes(progress.bytesDownloaded)}" +
                            " of ${formatBytes(progress.totalBytes)}"
                    else -> "${formatBytes(progress.bytesDownloaded)} received"
                }
            )
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setProgress(
                if (progress.isDeterminate) 100 else 0,
                if (progress.isDeterminate) progress.percent else 0,
                !progress.isDeterminate,
            )

        runCatching {
            NotificationManagerCompat.from(context)
                .notify(NotificationChannels.DOWNLOAD_NOTIFICATION_ID, builder.build())
        }
    }

    private fun postTerminal(
        title: String,
        text: String,
        ongoing: Boolean,
        autoCancel: Boolean,
    ) {
        NotificationChannels.ensureCreated(context)
        if (!canNotify()) return
        val builder = baseBuilder()
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(ongoing)
            .setAutoCancel(autoCancel)
            .setOnlyAlertOnce(true)
            .setSilent(true)
        runCatching {
            NotificationManagerCompat.from(context)
                .notify(NotificationChannels.DOWNLOAD_NOTIFICATION_ID, builder.build())
        }
    }

    private fun baseBuilder(): NotificationCompat.Builder =
        NotificationCompat.Builder(context, NotificationChannels.DOWNLOAD_CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(openAppIntent())

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context,
        0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** A denied POST_NOTIFICATIONS permission must never break a download. */
    private fun canNotify(): Boolean = runCatching {
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    }.getOrDefault(false)

    private companion object {
        const val MIN_INTERVAL_MS = 400L
    }
}
