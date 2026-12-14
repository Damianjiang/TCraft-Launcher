package top.tcraft.launcher

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import top.tcraft.launcher.terracotta.TerracottaController

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val exited = intent.getStringExtra(GameLauncher.EXTRA_GAME_EXIT)
        if (!exited.isNullOrBlank()) {
            GameLauncher.onGameExit(exited)
            intent.removeExtra(GameLauncher.EXTRA_GAME_EXIT)
        }
        intent.getStringExtra(InstanceShortcut.EXTRA_INSTANCE)?.let { name ->
            InstanceStore.init(this)
            InstanceStore.instances.firstOrNull { it.name == name }?.let { InstanceStore.select(it) }
        }
        LauncherPrefs.init(this)
        WindowMode.apply(this)
        setContent {
            LauncherRoot(this@MainActivity)
        }
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val exited = intent.getStringExtra(GameLauncher.EXTRA_GAME_EXIT)
        if (!exited.isNullOrBlank()) {
            GameLauncher.onGameExit(exited)
            intent.removeExtra(GameLauncher.EXTRA_GAME_EXIT)
        }
        intent.getStringExtra(InstanceShortcut.EXTRA_INSTANCE)?.let { name ->
            InstanceStore.init(this)
            InstanceStore.instances.firstOrNull { it.name == name }?.let { InstanceStore.select(it) }
        }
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
    }

    override fun onResume() {
        super.onResume()
        GameLauncher.refreshRunning(this)
        if (LauncherPrefs.isReady()) WindowMode.apply(this)
    }

    override fun onDestroy() {
        TerracottaController.clearPending()
        super.onDestroy()
    }
}
