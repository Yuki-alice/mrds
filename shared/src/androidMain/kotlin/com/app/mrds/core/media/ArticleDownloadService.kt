package com.app.mrds.core.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadService
import androidx.media3.exoplayer.scheduler.Scheduler
import kotlin.math.roundToInt

@OptIn(UnstableApi::class)
class ArticleDownloadService : DownloadService(
    FOREGROUND_NOTIFICATION_ID,
    DEFAULT_FOREGROUND_NOTIFICATION_UPDATE_INTERVAL,
) {
    override fun onCreate() {
        ensureNotificationChannel()
        super.onCreate()
    }

    override fun getDownloadManager(): DownloadManager =
        ArticleDownloadStore.get(applicationContext).downloadManager

    override fun getScheduler(): Scheduler? = null

    override fun getForegroundNotification(
        downloads: MutableList<Download>,
        notMetRequirements: Int,
    ): Notification {
        val active = downloads.firstOrNull {
            it.state == Download.STATE_DOWNLOADING || it.state == Download.STATE_QUEUED
        } ?: downloads.firstOrNull()
        val pct = active?.percentDownloaded?.takeIf { it >= 0f }?.roundToInt()?.coerceIn(0, 100)
        val bytesMb = (active?.bytesDownloaded ?: 0L) / (1024f * 1024f)
        val text = when {
            active == null -> "准备离线下载"
            pct != null -> "已完成 $pct% (${"%.1f".format(bytesMb)} MiB)"
            else -> "已下载 ${"%.1f".format(bytesMb)} MiB"
        }

        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        builder
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Mrds 离线下载")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (pct != null) {
            builder.setProgress(100, pct, false)
        } else {
            builder.setProgress(0, 0, true)
        }
        return builder.build()
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        Log.w(TAG, "Foreground service timeout startId=$startId fgsType=$fgsType; pausing downloads")
        ArticleDownloadStore.get(applicationContext).pauseAllForTimeout()
        super.onTimeout(startId, fgsType)
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "离线视频下载",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "用于保持后台离线视频下载并展示进度"
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "ArticleDownloadService"
        private const val CHANNEL_ID = "mrds_media_downloads"
        private const val FOREGROUND_NOTIFICATION_ID = 4101
    }
}
