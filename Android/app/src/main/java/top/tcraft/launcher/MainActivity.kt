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
        val exited = intent.getStringExtra(GameLauncher.EXTRA_GAME_EXIT)
        if (!exited.isNullOrBlank()) {
            GameLauncher.onGameExit(exited)
            intent.removeExtra(GameLauncher.EXTRA_GAME_EXIT)
        }
        LauncherPrefs.init(this)
        Lang.reloadFromPrefs()
        handleInstanceShortcut(intent)
        WindowMode.apply(this)
        LauncherPerformance.applyMaxFps(this)
        LauncherPerformance.installJankGuard(this)
        setContent {
            LauncherRoot(this@MainActivity)
        }
    }

    // Settle instances before the root composes.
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
        LauncherPrefs.syncFromDisk()
        if (LauncherPrefs.isReady()) {
            TclFonts.reloadFontScale()
            LauncherPerformance.applyMaxFps(this)
        }
        // The multiplayer room is driven by :game; refresh the UI mirror when
        // the user returns to the launcher (also covers the compliance gate).
        LinkStore.syncFromDisk(applicationContext)
        GameLauncher.refreshRunning(applicationContext)
        if (LauncherPrefs.isReady()) WindowMode.apply(this)
        CrashReporter.checkPending(applicationContext)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        RemoteIcons.trimMemory(level)
    }

    override fun onDestroy() {
        TerracottaController.clearPending()
        if (!isChangingConfigurations) CrashReporter.markCleanExit(this)
        super.onDestroy()
    }

}
