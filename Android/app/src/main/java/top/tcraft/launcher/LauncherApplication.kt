package top.tcraft.launcher

import android.app.Application
import android.os.Process

class LauncherApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Process start is the earliest safe point: crashes before the activity exists
        // still leave a report, and the watchdog marks this launch as unfinished.
        AppLog.init(this)
        CrashReporter.install(this)
        if (isMainProcess()) CrashReporter.markLaunch(this)
    }

    private fun isMainProcess(): Boolean {
        val pid = Process.myPid()
        val manager = getSystemService(ACTIVITY_SERVICE) as? android.app.ActivityManager
        val name = manager?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        return name == null || name == packageName
    }
}
