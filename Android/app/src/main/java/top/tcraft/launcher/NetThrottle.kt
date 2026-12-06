package top.tcraft.launcher

import java.io.InputStream
import java.io.OutputStream

object NetThrottle {
    private val lock = Any()
    private var windowStart = 0L
    private var windowBytes = 0L

    fun limitBytes(): Long {
        val raw = LauncherPrefs.settingString("SystemSpeedLimit").trim()
        if (raw.isEmpty()) return 0L
        val number = raw.filter { it.isDigit() || it == '.' }.toDoubleOrNull() ?: return 0L
        if (number <= 0) return 0L
        val upper = raw.uppercase()
        return when {
            upper.contains("M") -> (number * 1024 * 1024).toLong()
            upper.contains("K") -> (number * 1024).toLong()
            else -> (number * 1024).toLong()
        }
    }

    fun throttle(bytes: Int) {
        if (bytes <= 0) return
        val limit = limitBytes()
        if (limit <= 0) return
        synchronized(lock) {
            val now = System.currentTimeMillis()
            if (windowStart == 0L || now - windowStart >= 1000L) {
                windowStart = now
                windowBytes = 0
            }
            windowBytes += bytes
            if (windowBytes > limit) {
                val wait = 1000L - (System.currentTimeMillis() - windowStart)
                if (wait > 0) {
                    runCatching { Thread.sleep(wait) }
                }
                windowStart = System.currentTimeMillis()
                windowBytes = 0
            }
        }
    }

    fun copy(input: InputStream, output: OutputStream): Long = copy(input, output, null)

    fun copy(input: InputStream, output: OutputStream, onBytes: ((Long) -> Unit)?): Long {
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            output.write(buffer, 0, count)
            total += count
            onBytes?.invoke(total)
            throttle(count)
        }
        return total
    }
}
