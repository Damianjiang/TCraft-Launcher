package top.tcraft.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import top.tcraft.launcher.terracotta.TerracottaController
import top.tcraft.launcher.ui.components.RemoteIcons

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        installCrashLogger()
        val exited = intent.getStringExtra(GameLauncher.EXTRA_GAME_EXIT)
        if (!exited.isNullOrBlank()) {
            GameLauncher.onGameExit(exited)
            intent.removeExtra(GameLauncher.EXTRA_GAME_EXIT)
        }
        LauncherPrefs.init(this)
        Lang.reloadFromPrefs()
        handleInstanceShortcut(intent)
        WindowMode.apply(this)
        setContent {
            LauncherRoot(this@MainActivity)
        }
    }

    // Instance list and selection must be settled before the root composes;
    // a background init could race the startup coroutine and drop the shortcut pick
    private fun handleInstanceShortcut(intent: android.content.Intent) {
        val name = intent.getStringExtra(InstanceShortcut.EXTRA_INSTANCE) ?: return
        InstanceStore.init(applicationContext)
        InstanceStore.instances.firstOrNull { it.name == name }?.let { InstanceStore.select(it) }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val exited = intent.getStringExtra(GameLauncher.EXTRA_GAME_EXIT)
        if (!exited.isNullOrBlank()) {
            GameLauncher.onGameExit(exited)
            intent.removeExtra(GameLauncher.EXTRA_GAME_EXIT)
        }
        handleInstanceShortcut(intent)
    }

    @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: android.content.Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == TerracottaController.REQUEST_VPN) {
            TerracottaController.onVpnResult(resultCode == RESULT_OK)
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        LauncherPrefs.refreshSystemDarkMode()
        Lang.reloadFromPrefs()
    }

    override fun onResume() {
        super.onResume()
        GameLauncher.refreshRunning(applicationContext)
        if (LauncherPrefs.isReady()) WindowMode.apply(this)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        RemoteIcons.trimMemory(level)
    }

    override fun onDestroy() {
        TerracottaController.clearPending()
        super.onDestroy()
    }

    // Save uncaught exceptions for the next launch before the default handler ends the process.
    private fun installCrashLogger() {
        if (crashLoggerInstalled) return
        crashLoggerInstalled = true
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { CrashReporter.record(applicationContext, thread, error) }
            previous?.uncaughtException(thread, error)
        }
    }

    private companion object {
        var crashLoggerInstalled = false
    }
}
