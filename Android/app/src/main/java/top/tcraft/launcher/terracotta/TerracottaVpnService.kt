package top.tcraft.launcher.terracotta

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import top.tcraft.launcher.Lang
import top.tcraft.launcher.LinkStore
import top.tcraft.launcher.MainActivity

class TerracottaVpnService : VpnService() {
    companion object {
        const val ACTION_START = "top.tcraft.launcher.terracotta.START"
        const val ACTION_STOP = "top.tcraft.launcher.terracotta.STOP"
        const val ACTION_UPDATE = "top.tcraft.launcher.terracotta.UPDATE"
        const val EXTRA_STATE = "state"
        private const val CHANNEL_ID = "terracotta_vpn"
        private const val NOTIFICATION_ID = 0x7C01

        @Volatile
        var running: Boolean = false
            private set
    }

    private var vpnInterface: ParcelFileDescriptor? = null
    private var lastState: String = Lang.translate("正在建立连接")

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // The service can be started alone (e.g. STOP from the main process
        // after the game exited); bind the :game writer before any cleanup.
        LinkStore.init(applicationContext)
        running = true
        val action = intent?.action
        if (action == ACTION_STOP) {
            // This service runs in :game, the same process as the Terracotta
            // core, so the native cleanup must happen here (ZL2 same layout).
            TerracottaController.onServiceStop()
            // Promote to foreground before stopping.
            createChannel()
            runCatching { startForegroundCompat() }
            cleanup()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        createChannel()
        lastState = intent?.getStringExtra(EXTRA_STATE) ?: lastState
        startForegroundCompat()
        if (action == ACTION_UPDATE) return START_STICKY
        if (vpnInterface != null) return START_STICKY

        val request = runCatching { TerracottaAndroidAPI.getPendingVpnServiceRequest() }.getOrNull()
        if (request == null) {
            cleanup()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }
        val builder = Builder()
            .setSession(Lang.translate("TCraft 联机"))
            .setMtu(1500)
        try {
            builder.addDisallowedApplication(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            // Builder stays valid; record it so VPN setup issues are diagnosable.
            top.tcraft.launcher.AppLog.log("TerracottaVpn", "cannot disallow own package")
        }
        closeTunnel()
        vpnInterface = request.startVpnService(builder)
        return START_STICKY
    }

    override fun onRevoke() {
        TerracottaController.onVpnRevoked()
        cleanup()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
        super.onRevoke()
    }

    override fun onDestroy() {
        cleanup()
        super.onDestroy()
    }

    private fun closeTunnel() {
        runCatching { vpnInterface?.close() }
        vpnInterface = null
    }

    private fun cleanup() {
        closeTunnel()
        runCatching { getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
        running = false
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java)
        val channel = NotificationChannel(
            CHANNEL_ID,
            Lang.translate("TCraft 联机"),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = Lang.translate("联机隧道运行状态")
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pending = PendingIntent.getActivity(
            this,
            0x7C02,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(Lang.translate("TCraft 联机"))
            .setContentText(lastState)
            .setContentIntent(pending)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun startForegroundCompat() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

}
