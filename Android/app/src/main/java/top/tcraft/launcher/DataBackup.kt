package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class BackupResult(val files: Int, val bytes: Long)

object DataBackup {
    private const val SCHEMA = 1
    private val MAX_SINGLE_FILE = 256L * 1024 * 1024

    fun export(context: Context, uri: Uri): BackupResult {
        context.contentResolver.openOutputStream(uri)?.use { raw ->
            return writeBackup(context, raw)
        } ?: throw IllegalStateException("无法写入备份文件")
    }

    fun exportToFile(context: Context, target: File): BackupResult {
        target.parentFile?.mkdirs()
        target.outputStream().buffered().use { raw ->
            return writeBackup(context, raw)
        }
    }

    private fun writeBackup(context: Context, raw: java.io.OutputStream): BackupResult {
        val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
        val dataRoot = context.filesDir
        var count = 0
        var bytes = 0L
        val buffer = ByteArray(64 * 1024)
        ZipOutputStream(raw.buffered()).use { zip ->
            val manifest = JSONObject()
                .put("app", "TCraft Launcher")
                .put("version", BuildConfig.VERSION_NAME)
                .put("schema", SCHEMA)
                .put("time", System.currentTimeMillis())
                .put("note", "包含启动器设置、实例配置、控制布局、皮肤、背景、字体与音乐；登录凭据已剔除；不包含游戏文件与 Java 运行时。")
            zip.putNextEntry(ZipEntry("tcl-backup.json"))
            zip.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            prefsDir.listFiles()?.filter { it.isFile && it.extension == "xml" }?.forEach { file ->
                val rawPrefs = runCatching { file.readText() }.getOrNull() ?: return@forEach
                val sanitized = runCatching { stripStoredTokens(rawPrefs) }
                    .onFailure { AppLog.log("DataBackup", "脱敏失败 ${file.name}：${it.message}") }
                    .getOrDefault(rawPrefs)
                zip.putNextEntry(ZipEntry("shared_prefs/${file.name}"))
                val entryBytes = sanitized.toByteArray(Charsets.UTF_8)
                zip.write(entryBytes)
                bytes += entryBytes.size
                zip.closeEntry()
                count++
            }

            val roots = listOf(
                File(dataRoot, "controls"),
                File(dataRoot, "TCL")
            )
            roots.forEach { root ->
                if (!root.exists()) return@forEach
                root.walkTopDown().forEach { file ->
                    if (!file.isFile || file.length() > MAX_SINGLE_FILE) return@forEach
                    val relative = file.relativeTo(dataRoot).invariantSeparatorsPath
                    if (relative.startsWith("TCL/backups/")) return@forEach
                    zip.putNextEntry(ZipEntry("files/$relative"))
                    FileInputStream(file).use { input ->
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            zip.write(buffer, 0, read)
                            bytes += read
                        }
                    }
                    zip.closeEntry()
                    count++
                }
            }
        }
        return BackupResult(count, bytes)
    }

    // Blank stored token fields before packaging so backups never carry plaintext credentials.
    private fun stripStoredTokens(raw: String): String {
        var out = raw
        arrayOf("accessToken", "refreshToken", "clientToken").forEach { key ->
            out = out.replace(
                Regex("(&quot;$key&quot;\\s*:\\s*)&quot;[^&]*&quot;"),
                "$1&quot;&quot;"
            )
        }
        return out
    }

    fun import(context: Context, uri: Uri): BackupResult {
        val staging = File(context.cacheDir, "backup-${System.currentTimeMillis()}").apply { mkdirs() }
        var count = 0
        var bytes = 0L
        try {
            val buffer = ByteArray(64 * 1024)
            context.contentResolver.openInputStream(uri)?.use { raw ->
                ZipInputStream(raw.buffered()).use { zip ->
                    var entries = 0
                    while (true) {
                        val entry = zip.nextEntry ?: break
                        entries++
                        if (entries > 20000) throw IllegalStateException("备份文件条目过多")
                        val name = entry.name.replace('\\', '/')
                        if (name.isBlank() || name.startsWith("/") || name.contains("..")) {
                            zip.closeEntry()
                            continue
                        }
                        if (!(name.startsWith("shared_prefs/") || name.startsWith("files/") ||
                                name == "tcl-backup.json")
                        ) {
                            zip.closeEntry()
                            continue
                        }
                        val target = File(staging, name)
                        if (!target.canonicalPath.startsWith(staging.canonicalPath + File.separator)) {
                            zip.closeEntry()
                            continue
                        }
                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            if (name.endsWith(".xml") && !name.startsWith("shared_prefs/")) {
                                zip.closeEntry()
                                continue
                            }
                            target.parentFile?.mkdirs()
                            FileOutputStream(target).use { output ->
                                while (true) {
                                    val read = zip.read(buffer)
                                    if (read <= 0) break
                                    output.write(buffer, 0, read)
                                    bytes += read
                                }
                            }
                            count++
                        }
                        zip.closeEntry()
                    }
                }
            } ?: throw IllegalStateException("无法读取备份文件")

            val manifest = File(staging, "tcl-backup.json")
            if (!manifest.isFile) throw IllegalStateException("不是有效的 TCL 启动器备份")
            val schema = runCatching { JSONObject(manifest.readText()).optInt("schema", 0) }.getOrDefault(0)
            if (schema <= 0 || schema > SCHEMA) throw IllegalStateException("备份版本不兼容")

            val backupDir = File(context.filesDir, "TCL/backups").apply { mkdirs() }
            val auto = File(backupDir, "auto-${System.currentTimeMillis()}.zip")
            runCatching { exportToFile(context, auto) }
                .onFailure { AppLog.log("DataBackup", "备份当前数据失败：${it.message}") }
            backupDir.listFiles()?.filter { it.isFile && it.name.startsWith("auto-") }
                ?.sortedByDescending { it.lastModified() }
                ?.drop(3)
                ?.forEach { it.delete() }

            val prefsDir = File(context.applicationInfo.dataDir, "shared_prefs")
            // Drop stale on-disk SP first so keys absent from the backup cannot survive restore.
            prefsDir.listFiles()?.filter { it.isFile && it.extension == "xml" }
                ?.forEach { file ->
                    runCatching { file.delete() }
                        .onFailure { AppLog.log("DataBackup", "清除旧设置失败 ${file.name}") }
                }
            File(staging, "shared_prefs").listFiles()?.forEach { file ->
                if (file.isFile && file.extension == "xml") {
                    file.copyTo(File(prefsDir, file.name), overwrite = true)
                }
            }
            File(staging, "files").walkTopDown().filter { it.isFile }.forEach { file ->
                val relative = file.relativeTo(File(staging, "files"))
                val target = File(context.filesDir, relative.invariantSeparatorsPath)
                target.parentFile?.mkdirs()
                file.copyTo(target, overwrite = true)
            }
            return BackupResult(count, bytes)
        } finally {
            staging.deleteRecursively()
        }
    }

    fun restart(context: Context) {
        val intent = android.content.Intent(context, MainActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        }
        context.startActivity(intent)
        android.os.Process.killProcess(android.os.Process.myPid())
        kotlin.system.exitProcess(0)
    }
}
