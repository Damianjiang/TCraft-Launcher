package top.tcraft.launcher

import android.content.Context
import android.os.Build
import android.os.Environment
import java.io.File

object GamePaths {
    // Reuse the shared .minecraft layout so existing installs are found without copying.
    private const val SHARED_DIR = "FCL/.minecraft"

    fun internalRoot(context: Context): File = File(context.filesDir, "game")

    fun sharedRoot(): File = File(Environment.getExternalStorageDirectory(), SHARED_DIR)

    fun externalRoot(context: Context): File {
        val base = context.getExternalFilesDir(null) ?: return internalRoot(context)
        return File(base, ".minecraft")
    }

    fun defaultRoot(context: Context): File {
        val shared = sharedRoot()
        if (sharedStorageGranted(context) && usable(shared)) return shared
        return externalRoot(context).let { if (usable(it)) it else internalRoot(context).apply { mkdirs() } }
    }

    fun root(context: Context): File {
        val configured = LauncherPrefs.settingString("GameRoot").trim()
        if (configured.isNotBlank()) {
            val file = runCatching { File(configured) }.getOrNull()
            if (file != null && file.isAbsolute && usable(file)) return file
        }
        return defaultRoot(context)
    }

    // Read-only check; directory creation stays at install/launch time
    private fun usable(file: File): Boolean =
        runCatching { file.isDirectory && file.canWrite() }.getOrDefault(false)

    private fun sharedStorageGranted(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            context.checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
        }

    fun isDefault(context: Context): Boolean =
        LauncherPrefs.settingString("GameRoot").trim().isBlank()

    fun isExternal(context: Context): Boolean {
        val root = root(context).absolutePath
        val internal = internalRoot(context).absolutePath
        return root != internal
    }

    fun isAppExternal(context: Context): Boolean {
        val root = root(context).absolutePath
        return root == externalRoot(context).absolutePath ||
            root.startsWith((context.getExternalFilesDir(null)?.absolutePath ?: "\u0000"))
    }

    fun isCustom(context: Context): Boolean =
        !isDefault(context) && isExternal(context) && !isAppExternal(context)

    fun kindLabel(context: Context): String = when {
        isDefault(context) -> "默认目录"
        isCustom(context) -> "自定义目录"
        isAppExternal(context) -> "应用外部存储"
        else -> "应用内部存储"
    }

    fun customPath(context: Context): String =
        if (isCustom(context)) root(context).absolutePath else ""

    fun externalAvailable(context: Context): Boolean =
        context.getExternalFilesDir(null) != null

    fun mavenPath(name: String): String {
        val parts = name.trim().split(':')
        if (parts.size < 3) return ""
        val group = parts[0].replace('.', '/')
        val artifact = parts[1]
        val version = parts[2]
        val classifier = parts.getOrNull(3).orEmpty()
        val suffix = if (classifier.isBlank()) "" else "-$classifier"
        return "$group/$artifact/$version/$artifact-$version$suffix.jar"
    }
}
