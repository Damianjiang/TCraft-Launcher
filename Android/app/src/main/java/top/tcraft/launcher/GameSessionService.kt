package top.tcraft.launcher

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import androidx.core.app.ServiceCompat
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

class GameSessionService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    // startForegroundService() allows only seconds before force-stop.
    override fun onCreate() {
        super.onCreate()
        val error = runCatching { startForegroundCompat() }.exceptionOrNull()
        LaunchTrace.mark(this, "fgs-onCreate-foreground", "error=${error?.javaClass?.simpleName ?: "none"}")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        intent?.getStringExtra(EXTRA_INSTANCE)?.let { lastInstanceName = it }
        LaunchTrace.mark(this, "fgs-onStartCommand")
        val error = runCatching { startForegroundCompat() }.exceptionOrNull()
        LaunchTrace.mark(this, "fgs-foreground", "error=${error?.javaClass?.simpleName ?: "none"}")
        return START_NOT_STICKY
    }

    private var lastInstanceName: String? = null

    // A disabled or muted channel cannot host an ongoing foreground notification.
    private fun ensureChannel(manager: NotificationManager): String {
        val primary = manager.getNotificationChannel(CHANNEL_ID)
        val disabled = primary != null && primary.importance == NotificationManager.IMPORTANCE_NONE
        val channelId = if (disabled) CHANNEL_ID_FALLBACK else CHANNEL_ID
        if (manager.getNotificationChannel(channelId) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    channelId,
                    Lang.translate("游戏会话"),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    setSound(null, null)
                    enableVibration(false)
                }
            )
        }
        return channelId
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        val channelId = ensureChannel(manager)
        LaunchTrace.mark(this, "fgs-channel", channelId)
        val content = Intent(this, GameActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            content,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = Lang.translate("游戏运行中")
        val instanceName = lastInstanceName.orEmpty()
        val builder = Notification.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(if (instanceName.isBlank()) title else "$title · $instanceName")
            .setContentText(Lang.translate("点此返回游戏"))
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setShowWhen(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        }
        val notification = builder.build()
        // SpecialUse is Android 14+; older versions pass 0.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    companion object {
        private const val NOTIFICATION_ID = 1302
        private const val CHANNEL_ID = "game_session"
        private const val CHANNEL_ID_FALLBACK = "game_session_active"
        private const val EXTRA_INSTANCE = "instance_name"

        // Android 12+ FGS limits require a foreground caller.
        fun start(context: Context, instanceName: String = "") {
            val error = runCatching {
                val intent = Intent(context, GameSessionService::class.java)
                    .putExtra(EXTRA_INSTANCE, instanceName)
                context.startForegroundService(intent)
            }.exceptionOrNull()
            LaunchTrace.mark(context, "fgs-start", "error=${error?.javaClass?.simpleName ?: "none"}")
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, GameSessionService::class.java)) }
        }
    }
}
