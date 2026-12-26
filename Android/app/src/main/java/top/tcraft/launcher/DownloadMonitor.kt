package top.tcraft.launcher

import android.os.SystemClock
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.max

object DownloadMonitor {
    data class Stats(
        val bytes: Long = 0L,
        val total: Long = -1L,
        val speed: Long = 0L,
        val active: Int = 0,
        val connections: Int = 0,
        val filesDone: Int = 0,
        val filesTotal: Int = 0
    ) {
        val percent: Float
            get() = if (total > 0L) (bytes.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
        val remainingSeconds: Long
            get() = if (speed > 0L && total > bytes) (total - bytes) / speed else -1L
    }

    private data class Entry(
        var bytes: Long = 0L,
        var total: Long = -1L,
        var connections: Int = 0
    )

    private val entries = ConcurrentHashMap<Long, Entry>()
    private val nextId = AtomicLong(1L)
    private var filesDone = 0
    private var filesTotal = 0
    private var sampleTime = 0L
    private var sampleBytes = 0L
    private var currentSpeed = 0L

    @Synchronized
    fun reset() {
        entries.clear()
        filesDone = 0
        filesTotal = 0
        sampleTime = 0L
        sampleBytes = 0L
        currentSpeed = 0L
    }

    @Synchronized
    fun begin(): Long {
        val id = nextId.getAndIncrement()
        entries[id] = Entry()
        return id
    }

    // Single begin/finally finish wrapper for any monitored operation.
    suspend fun <T> tracked(block: suspend (Long) -> T): T {
        val id = begin()
        try {
            return block(id)
        } finally {
            finish(id)
        }
    }

    @Synchronized
    fun setTotal(id: Long, total: Long) {
        entries[id]?.total = total
    }

    @Synchronized
    fun update(id: Long, bytes: Long, total: Long, connections: Int = 0) {
        val entry = entries[id] ?: return
        entry.bytes = max(0L, bytes)
        if (total >= 0L) entry.total = total
        if (connections > 0) entry.connections = connections
        refreshSpeed()
    }

    @Synchronized
    fun finish(id: Long) {
        entries.remove(id)
        refreshSpeed()
    }

    @Synchronized
    fun setFiles(done: Int, total: Int) {
        filesDone = done.coerceAtLeast(0)
        filesTotal = total.coerceAtLeast(0)
    }

    @Synchronized
    fun snapshot(): Stats {
        refreshSpeed()
        val bytes = entries.values.sumOf { it.bytes }
        val totals = entries.values.map { it.total }.filter { it >= 0L }
        val total = if (totals.isEmpty()) -1L else totals.sum()
        return Stats(
            bytes = bytes,
            total = total,
            speed = currentSpeed,
            active = entries.size,
            connections = entries.values.maxOfOrNull { it.connections } ?: 0,
            filesDone = filesDone,
            filesTotal = filesTotal
        )
    }

    private fun refreshSpeed() {
        val now = SystemClock.elapsedRealtime()
        val bytes = entries.values.sumOf { it.bytes }
        if (sampleTime == 0L) {
            sampleTime = now
            sampleBytes = bytes
            return
        }
        val elapsed = now - sampleTime
        if (elapsed >= 500L) {
            currentSpeed = ((bytes - sampleBytes).coerceAtLeast(0L) * 1000L) / elapsed
            sampleTime = now
            sampleBytes = bytes
        }
    }

    fun formatBytes(value: Long): String {
        if (value < 0L) return "未知"
        if (value < 1024L) return "$value B"
        val kb = value / 1024.0
        if (kb < 1024.0) return String.format(java.util.Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(java.util.Locale.US, "%.1f MB", mb)
        return String.format(java.util.Locale.US, "%.2f GB", mb / 1024.0)
    }

    fun formatSpeed(value: Long): String {
        if (value <= 0L) return "0 B/s"
        return formatBytes(value) + "/s"
    }
}
