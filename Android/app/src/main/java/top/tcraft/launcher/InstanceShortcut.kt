package top.tcraft.launcher

import android.content.Context
import android.content.Intent
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import top.tcraft.launcher.model.Instance
import java.security.MessageDigest

object InstanceShortcut {
    fun request(context: Context, instance: Instance): Boolean = runCatching {
        val launch = Intent(context, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_LAUNCHER)
            putExtra(EXTRA_INSTANCE, instance.name)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val shortcut = ShortcutInfoCompat.Builder(context, "tcl-instance-${stableId(instance)}")
            .setShortLabel(instance.name.take(10))
            .setLongLabel(instance.name)
            .setIcon(IconCompat.createWithResource(context, instance.icon))
            .setIntent(launch)
            .build()
        ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
        true
    }.getOrDefault(false)

    private fun stableId(instance: Instance): String {
        val raw = "${instance.gameDir}|${instance.version}"
        val digest = MessageDigest.getInstance("SHA-1")
        return digest.digest(raw.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    }

    const val EXTRA_INSTANCE = "tcl_shortcut_instance"
}
