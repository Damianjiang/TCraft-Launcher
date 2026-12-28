package top.tcraft.launcher

import android.content.Context
import java.io.File

data class JavaRuntimeLayout(
    val home: File,
    val libDir: File,
    val jliDir: File,
    val jvmDir: File,
    val arch: String
) {
}

object JavaRuntime {
    private val archNames = listOf("aarch64", "arm64", "arm", "arm32", "x86_64", "amd64", "i386", "i686", "x86")

    fun layout(javaPath: String): JavaRuntimeLayout? {
        val executable = File(javaPath)
        val home = executable.parentFile?.parentFile ?: return null
        if (!home.isDirectory) return null
        val declared = releaseArch(home)
        val candidates = LinkedHashSet<String>()
        if (declared.isNotBlank()) candidates.add(declared)
        File(home, "lib").listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?.filter { it in archNames }
            ?.forEach { candidates.add(it) }
        var arch = ""
        var libDir = File(home, "lib")
        for (candidate in candidates) {
            val dir = File(home, "lib/$candidate")
            if (File(dir, "libjava.so").isFile || File(dir, "server/libjvm.so").isFile) {
                arch = candidate
                libDir = dir
                break
            }
        }
        if (!File(libDir, "libjava.so").isFile && !File(libDir, "server/libjvm.so").isFile) {
            for (candidate in candidates) {
                val dir = File(home, "lib/$candidate")
                if (dir.isDirectory) {
                    arch = candidate
                    libDir = dir
                    break
                }
            }
        }
        val jvmDir = when {
            File(libDir, "server/libjvm.so").isFile -> File(libDir, "server")
            File(libDir, "client/libjvm.so").isFile -> File(libDir, "client")
            else -> libDir
        }
        val jliDir = File(libDir, "jli").takeIf { it.isDirectory } ?: libDir
        return JavaRuntimeLayout(home, libDir, jliDir, jvmDir, arch)
    }

    fun libraryPath(
        context: Context,
        javaPath: String,
        lwjglNatives: File,
        extra: List<File> = emptyList()
    ): String {
        val entries = LinkedHashSet<String>()
        layout(javaPath)?.let { runtime ->
            // libjvm.so 所在目录必须放在 LD_LIBRARY_PATH 首位：OpenJDK 启动器（libjli）
            // 发现 LD_LIBRARY_PATH 含 lib/server|lib/client 且首项不是 JVM 目录时，会重新
            // exec bin/java 来刷新环境；Android 10+ 禁止 exec 应用数据目录下的文件
            // （Permission denied），会直接报 “Error: trying to exec .../bin/java”。
            entries.add(runtime.jvmDir.absolutePath)
            entries.add(runtime.libDir.absolutePath)
            entries.add(runtime.jliDir.absolutePath)
        }
        entries.add(context.filesDir.absolutePath + "/runtime/jna")
        extra.forEach { entries.add(it.absolutePath) }
        val sixtyFour = android.os.Build.SUPPORTED_64_BIT_ABIS.isNotEmpty()
        val systemDirs = if (sixtyFour) {
            listOf("/system/lib64", "/vendor/lib64", "/vendor/lib64/hw", "/system_ext/lib64")
        } else {
            listOf("/system/lib", "/vendor/lib", "/vendor/lib/hw", "/system_ext/lib")
        }
        systemDirs.forEach { entries.add(it) }
        entries.add(lwjglNatives.absolutePath)
        entries.add(context.applicationInfo.nativeLibraryDir)
        return entries.joinToString(":")
    }

    fun majorVersion(home: File): Int {
        val raw = releaseValue(home, "JAVA_VERSION")
            .ifBlank { releaseValue(home, "JAVA_RUNTIME_VERSION") }
            .trim()
        if (raw.isBlank()) return 0
        val first = raw.takeWhile { it.isDigit() }.toIntOrNull() ?: return 0
        if (first != 1) return first
        val rest = raw.substringAfter('.', "")
        return rest.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
    }

    fun releaseValue(home: File, key: String): String {
        val release = File(home, "release")
        if (!release.isFile) return ""
        return runCatching {
            release.useLines { lines ->
                lines.firstOrNull { it.startsWith("$key=") }
                    ?.substringAfter('=')
                    ?.trim()
                    ?.trim('"')
                    .orEmpty()
            }
        }.getOrDefault("")
    }

    private fun releaseArch(home: File): String {
        val raw = releaseValue(home, "OS_ARCH").lowercase()
        return when {
            raw.isBlank() -> ""
            raw == "aarch64" || raw == "arm64" -> "aarch64"
            raw.startsWith("arm") -> "arm"
            raw == "amd64" || raw == "x86_64" -> "x86_64"
            raw == "i386" || raw == "i486" || raw == "i586" || raw == "i686" || raw == "x86" -> "i386"
            else -> raw
        }
    }
}
