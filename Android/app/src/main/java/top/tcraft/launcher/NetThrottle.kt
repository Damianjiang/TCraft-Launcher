package top.tcraft.launcher

import java.io.InputStream
import java.io.OutputStream
import java.io.RandomAccessFile

class RandomAccessOutputStream(private val raf: RandomAccessFile) : OutputStream() {
    override fun write(b: Int) = raf.write(b)
    override fun write(b: ByteArray, off: Int, len: Int) = raf.write(b, off, len)
}

object NetThrottle {
    private val lock = Any()
    private var windowStart = 0L
    private var windowBytes = 0L

    @Volatile private var cachedLimit = 0L
    @Volatile private var cachedAt = 0L

    fun limitBytes(): Long {
        val now = System.currentTimeMillis()
        if (cachedAt != 0L && now - cachedAt < 1000L) return cachedLimit
        val raw = LauncherPrefs.settingString("SystemSpeedLimit").trim()
        val number = raw.filter { it.isDigit() || it == '.' }.toDoubleOrNull()
        val limit = if (number == null || number <= 0) 0L else {
            val upper = raw.uppercase()
            when {
                upper.contains("M") -> (number * 1024 * 1024).toLong()
                else -> (number * 1024).toLong()
            }
        }
        cachedLimit = limit
        cachedAt = now
        return limit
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

    // Single stream-copy primitive for every download path; onBytes reports each chunk.
    fun copy(
        input: InputStream,
        output: OutputStream,
        maxBytes: Long = Long.MAX_VALUE,
        bufferSize: Int = 64 * 1024,
        onBytes: (Long) -> Unit = {}
    ): Long {
        val buffer = ByteArray(bufferSize)
        var remain = maxBytes
        var total = 0L
        while (remain > 0L) {
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remain).toInt())
            if (count < 0) break
            output.write(buffer, 0, count)
            total += count
            remain -= count
            onBytes(count.toLong())
            throttle(count)
        }
        return total
    }
}
