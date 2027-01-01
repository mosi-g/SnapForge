package com.mosi.snapforge.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.mosi.snapforge.MainActivity
import com.mosi.snapforge.R
import com.mosi.snapforge.data.QueueStatus
import com.mosi.snapforge.engine.DownloadQueueManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Foreground service (dataSync) that keeps the download queue alive
 * when the UI is closed (v8). The queue itself lives in
 * [DownloadQueueManager]; this service only:
 *  - holds the process in the foreground while work is queued/running,
 *  - shows a progress notification with a cancel action,
 *  - stops itself as soon as the queue has no active items.
 *
 * Swiping the app from Recents does not stop it (no onTaskRemoved
 * override). If the system kills the process anyway, START_STICKY
 * recreates the service and the manager re-queues the interrupted item.
 *
 * Honest limit: Android 15+ caps dataSync foreground services
 * (about 6 hours per 24h). [onTimeout] then drops the foreground
 * state; the persisted queue resumes on next launch.
 */
class DownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var observing = false
    private var lastNotifyAt = 0L
    private var lastNotifiedKey: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        DownloadQueueManager.init(this)
        if (intent?.action == ACTION_CANCEL) {
            DownloadQueueManager.cancelActive()
        }
        // Must be called promptly after startForegroundService(), even
        // if the queue drained in the meantime; the observer below
        // stops the service right after in that case.
        startForegroundCompat(buildNotification())
        observeQueue()
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    /** Android 15+ dataSync time cap reached: drop foreground state. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun observeQueue() {
        if (observing) return
        observing = true
        scope.launch {
            DownloadQueueManager.queue.collect { queue ->
                val active = queue.any {
                    it.status == QueueStatus.QUEUED || it.status == QueueStatus.DOWNLOADING
                }
                if (!active) {
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    return@collect
                }
                val current = DownloadQueueManager.current()
                val key = "${current?.id}:${current?.progress?.toInt()}:${queue.size}"
                val now = System.currentTimeMillis()
                // Progress ticks are throttled in the manager already;
                // throttle notification posts once more here.
                if (key != lastNotifiedKey && now - lastNotifyAt >= 500L) {
                    lastNotifiedKey = key
                    lastNotifyAt = now
                    val manager = getSystemService(NotificationManager::class.java)
                    manager?.notify(NOTIFICATION_ID, buildNotification())
                }
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            if (isEnglish()) "Downloads" else "دانلودها",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = if (isEnglish()) {
                "Download progress while SnapForge is closed"
            } else {
                "پیشرفت دانلود وقتی SnapForge بسته است"
            }
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun isEnglish(): Boolean =
        getSharedPreferences("snapforge_prefs", Context.MODE_PRIVATE)
            .getString("app_language", null) == "en"

    private fun buildNotification(): Notification {
        val english = isEnglish()
        val current = DownloadQueueManager.current()
        val queued = DownloadQueueManager.queuedCount()
        val progress = current?.progress?.toInt()?.coerceIn(0, 100) ?: 0
        val downloading = current?.status == QueueStatus.DOWNLOADING

        val title = current?.title?.takeIf { it.isNotBlank() }
            ?: if (english) "Downloading…" else "در حال دانلود…"
        val text = buildString {
            if (downloading && progress > 0) {
                append("$progress%")
                val eta = current?.etaSeconds ?: -1L
                if (eta > 0) {
                    append(" • ")
                    append(if (english) "ETA " else "زمان باقی‌مانده ")
                    append(formatEta(eta))
                }
            } else {
                append(if (english) "Preparing download…" else "آماده‌سازی دانلود…")
            }
            if (queued > 0) {
                append(" • ")
                append(
                    if (english) "$queued more in queue"
                    else "$queued مورد دیگر در صف"
                )
            }
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, DownloadService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setProgress(100, progress, !downloading || progress <= 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                if (english) "Cancel download" else "لغو دانلود",
                cancelIntent,
            )
            .build()
    }

    private fun formatEta(seconds: Long): String {
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = seconds % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }

    companion object {
        private const val CHANNEL_ID = "snapforge_downloads"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_CANCEL = "com.mosi.snapforge.action.CANCEL_DOWNLOAD"

        fun start(context: Context) {
            val intent = Intent(context, DownloadService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }
    }
}
