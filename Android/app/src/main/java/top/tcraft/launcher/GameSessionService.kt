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

    // StartForegroundService() allows only a few seconds before the system force-stops the app.
    override fun onCreate() {
        super.onCreate()
        val error = runCatching { startForegroundCompat() }.exceptionOrNull()
        LaunchTrace.mark(this, "fgs-onCreate-foreground", "error=${error?.javaClass?.simpleName ?: "none"}")
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        LaunchTrace.mark(this, "fgs-onStartCommand")
        val error = runCatching { startForegroundCompat() }.exceptionOrNull()
        LaunchTrace.mark(this, "fgs-foreground", "error=${error?.javaClass?.simpleName ?: "none"}")
        return START_NOT_STICKY
    }

    private fun startForegroundCompat() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    Lang.translate("游戏会话"),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
        val content = Intent(this, GameActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        val pending = PendingIntent.getActivity(
            this,
            0,
            content,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_play)
            .setContentTitle(Lang.translate("游戏运行中"))
            .setContentText(Lang.translate("点此返回游戏"))
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
        // SpecialUse is only recognised on Android 14+; older versions pass 0.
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

        // Called while the app is foreground, as required by Android 12+ FGS limits.
        fun start(context: Context) {
            val error = runCatching {
                context.startForegroundService(Intent(context, GameSessionService::class.java))
            }.exceptionOrNull()
            LaunchTrace.mark(context, "fgs-start", "error=${error?.javaClass?.simpleName ?: "none"}")
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, GameSessionService::class.java)) }
        }
    }
}
