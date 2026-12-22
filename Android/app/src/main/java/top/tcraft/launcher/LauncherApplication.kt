package top.tcraft.launcher

import android.app.Application
import android.os.Process

class LauncherApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Process start is the earliest safe point for crash reports.
        AppLog.init(this)
        CrashReporter.install(this)
        if (isMainProcess()) {
            CrashReporter.markLaunch(this)
        }
        Thread({ Lang.warmUp(this) }, "tcl-lang-warmup").apply {
            isDaemon = true
            start()
        }
    }

    private fun isMainProcess(): Boolean {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
            return android.app.Application.getProcessName() == packageName
        }
        val pid = Process.myPid()
        val manager = getSystemService(ACTIVITY_SERVICE) as? android.app.ActivityManager
        val name = manager?.runningAppProcesses?.firstOrNull { it.pid == pid }?.processName
        return name == null || name == packageName
    }
}
