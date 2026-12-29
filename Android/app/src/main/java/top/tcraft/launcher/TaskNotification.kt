package top.tcraft.launcher

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

// Ongoing notification keeps tasks classified as active work.
object TaskNotification {
    private const val CHANNEL_ID = "tcraft_download_tasks"
    private const val NOTIFICATION_ID = 4102
    private var job: Job? = null
    @Volatile
    private var channelReady = false
    @Volatile
    private var lastSignature: String? = null

    fun enabled(context: Context): Boolean =
        LauncherPrefs.settingBool("SystemTaskNotification", true) && canPost(context)

    private fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun start(context: Context) {
        if (!enabled(context)) return
        if (job?.isActive == true) return
        lastSignature = null
        val app = context.applicationContext
        job = CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            while (isActive) {
                if (!InstallManager.running) break
                update(app, DownloadMonitor.snapshot(), activeLabel())
                delay(1000L)
            }
            cancel(app)
        }
    }

    fun stop(context: Context) {
        job?.cancel()
        job = null
        lastSignature = null
        cancel(context)
    }

    private fun activeLabel(): String {
        val task = InstallManager.tasks.firstOrNull { it.state == InstallManager.STATE_RUNNING }
            ?: InstallManager.tasks.firstOrNull { it.state == InstallManager.STATE_QUEUED }
        return when {
            task == null -> "TCraft"
            task.javaMajor > 0 -> "Java ${task.javaMajor} 运行时"
            task.isResource -> task.resourceProject?.title.orEmpty()
            else -> "${task.version.id} · ${task.type}"
        }
    }

    private fun update(context: Context, stats: DownloadMonitor.Stats, label: String) {
        val manager = NotificationManagerCompat.from(context)
        if (!canPost(context)) return
        ensureChannel(context)
        val remaining = (stats.filesTotal - stats.filesDone).coerceAtLeast(0)
        val percent = if (stats.total > 0L)
            (stats.bytes * 100L / stats.total).coerceIn(0L, 100L).toInt()
        else 0
        val text = buildString {
            append(DownloadMonitor.formatSpeed(stats.speed))
            if (remaining > 0) append(" · 剩余 $remaining 个文件")
            if (stats.active > 0) append(" · ${stats.active} 线程")
        }
        // Stalled or paused tasks must not rebuild and post the same
        // notification every second; that is pure background IPC churn.
        val signature = "$label|$text|$percent"
        if (signature == lastSignature) return
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle(label)
            .setContentText(text)
            .setProgress(100, percent, percent == 0)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pending)
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
            .onSuccess { lastSignature = signature }
    }

    private fun cancel(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || channelReady) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) {
            channelReady = true
            return
        }
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "下载与安装任务", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )
        channelReady = true
    }
}
