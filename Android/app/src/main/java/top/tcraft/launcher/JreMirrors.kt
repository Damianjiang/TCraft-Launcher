package top.tcraft.launcher

import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL

/**
 * Download nodes for the Java runtime. Same idea as the launcher update source:
 * auto measures every node, fixed picks one, custom accepts a proxy prefix or a
 * full template.
 */
object JreMirrors {
    private const val RAW_ROOT =
        "https://raw.githubusercontent.com/FCL-Team/FoldCraftLauncher/main/FCL/src/main/jreAssets/app_runtime/java"
    private const val JSD_ROOT =
        "https://cdn.jsdelivr.net/gh/FCL-Team/FoldCraftLauncher@main/FCL/src/main/jreAssets/app_runtime/java"
    private const val PROBE_BYTES = 64 * 1024
    private const val CACHE_MS = 15 * 60 * 1000L

    const val MODE_AUTO = "auto"
    const val MODE_CUSTOM = "custom"
    const val LABEL_CUSTOM = "自定义"

    class Node(val label: String, val url: (String, String) -> String)

    val nodes: List<Node> = listOf(
        Node("gh-proxy.com") { v, n -> "https://gh-proxy.com/$RAW_ROOT/$v/$n" },
        Node("gh-proxy.org") { v, n -> "https://gh-proxy.org/$RAW_ROOT/$v/$n" },
        Node("ghfast.top") { v, n -> "https://ghfast.top/$RAW_ROOT/$v/$n" },
        Node("ghproxy.net") { v, n -> "https://ghproxy.net/$RAW_ROOT/$v/$n" },
        Node("ghproxy.imciel.com") { v, n -> "https://ghproxy.imciel.com/$RAW_ROOT/$v/$n" },
        Node("gh.llkk.cc") { v, n -> "https://gh.llkk.cc/$RAW_ROOT/$v/$n" },
        Node("github.moeyy.xyz") { v, n -> "https://github.moeyy.xyz/$RAW_ROOT/$v/$n" },
        Node("ghproxy.cc") { v, n -> "https://ghproxy.cc/$RAW_ROOT/$v/$n" },
        Node("gh.xxooo.cf") { v, n -> "https://gh.xxooo.cf/$RAW_ROOT/$v/$n" },
        Node("gh-proxy.net") { v, n -> "https://gh-proxy.net/$RAW_ROOT/$v/$n" },
        Node("hub.gitmirror.com") { v, n -> "https://hub.gitmirror.com/$RAW_ROOT/$v/$n" },
        Node("raw.gitmirror.com") { v, n ->
            "https://raw.gitmirror.com/FCL-Team/FoldCraftLauncher/main/FCL/src/main/jreAssets/app_runtime/java/$v/$n"
        },
        Node("jsDelivr") { v, n -> "$JSD_ROOT/$v/$n" },
        Node("Fastly jsDelivr") { v, n ->
            "https://fastly.jsdelivr.net/gh/FCL-Team/FoldCraftLauncher@main/FCL/src/main/jreAssets/app_runtime/java/$v/$n"
        },
        Node("GitHub 直连") { v, n -> "$RAW_ROOT/$v/$n" }
    )

    @Volatile
    private var cache: List<String>? = null

    @Volatile
    private var cacheAt = 0L

    @Volatile
    var lastResults: Map<String, Long?> = emptyMap()
        private set

    fun mode(): String {
        val raw = LauncherPrefs.settingString("SystemJreMirror", MODE_AUTO)
        return if (raw == MODE_CUSTOM || raw.startsWith("node:")) raw else MODE_AUTO
    }

    fun customBase(): String = LauncherPrefs.settingString("SystemJreMirrorUrl").trim()

    fun invalidate() {
        cache = null
        cacheAt = 0L
    }

    fun selectedLabel(): String = when {
        mode() == MODE_CUSTOM -> LABEL_CUSTOM
        mode().startsWith("node:") -> mode().removePrefix("node:")
        else -> "自动测速"
    }

    fun nodeLabels(): List<String> = nodes.map { it.label }

    private fun customUrl(version: String, name: String): String? {
        var base = customBase()
        if (base.isBlank()) return null
        if (!base.startsWith("http://") && !base.startsWith("https://")) return null
        val raw = "$RAW_ROOT/$version/$name"
        return when {
            base.contains("{url}") -> base.replace("{url}", raw)
            base.contains("{version}") || base.contains("{name}") ->
                base.replace("{version}", version).replace("{name}", name)
            base.trimEnd('/').endsWith("/java") ->
                "${base.trimEnd('/')}/$version/$name"
            else -> base + raw
        }
    }

    /**
     * Returns candidate URLs in the order they should be tried.
     * Auto mode measures first (unless cached), fixed mode starts with that node
     * and keeps the rest as fallback.
     */
    fun ordered(version: String, name: String, abi: String, onStage: (String) -> Unit = {}): List<String> {
        val out = LinkedHashSet<String>()
        val custom = if (mode() == MODE_CUSTOM) customUrl(version, name) else null
        if (custom != null) out.add(custom)
        val fixed = if (mode().startsWith("node:")) mode().removePrefix("node:") else null

        val ranked = if (mode() == MODE_AUTO) {
            rankedLabels(version, name, abi, onStage)
        } else {
            emptyList()
        }
        if (fixed != null) {
            nodes.firstOrNull { it.label == fixed }?.let { out.add(it.url(version, name)) }
        }
        if (mode() == MODE_AUTO) {
            ranked.forEach { label -> nodes.firstOrNull { it.label == label }?.let { out.add(it.url(version, name)) } }
        }
        nodes.forEach { out.add(it.url(version, name)) }
        if (custom != null) out.add(custom)
        return out.toList()
    }

    private fun rankedLabels(version: String, name: String, abi: String, onStage: (String) -> Unit): List<String> {
        val cached = cache
        if (cached != null && SystemClock.elapsedRealtime() - cacheAt < CACHE_MS) return cached
        onStage("正在测速下载节点…")
        val results = measureAll(version, name, abi)
        lastResults = results
        val ranked = results.filterValues { it != null }
            .entries.sortedByDescending { it.value ?: 0L }
            .map { it.key }
            .ifEmpty { nodes.map { it.label } }
        cache = ranked
        cacheAt = SystemClock.elapsedRealtime()
        return ranked
    }

    fun speedTest(version: String, name: String, abi: String): Map<String, Long?> {
        val results = measureAll(version, name, abi)
        lastResults = results
        cache = results.filterValues { it != null }.entries.sortedByDescending { it.value ?: 0L }.map { it.key }
            .ifEmpty { nodes.map { it.label } }
        cacheAt = SystemClock.elapsedRealtime()
        return results
    }

    private fun measureAll(version: String, name: String, abi: String): Map<String, Long?> {
        val targets = LinkedHashMap<String, String>()
        nodes.forEach { targets[it.label] = it.url(version, name) }
        customUrl(version, name)?.let { targets[LABEL_CUSTOM] = it }
        val result = java.util.concurrent.ConcurrentHashMap<String, Long>()
        val threads = targets.entries.map { (label, url) ->
            Thread({
                measure(url)?.let { result[label] = it }
            }, "tcl-jre-ping").apply {
                isDaemon = true
                start()
            }
        }
        threads.forEach { it.join(9000L) }
        return targets.keys.associateWith { result[it] }
    }

    // Throughput score over a small range: bytes per second, null when unreachable.
    private fun measure(url: String): Long? {
        var connection: HttpURLConnection? = null
        return try {
            connection = NetworkSettings.connection(URL(url)).apply {
                connectTimeout = 6000
                readTimeout = 6000
                setRequestProperty("Range", "bytes=0-$PROBE_BYTES")
                setRequestProperty("Accept-Encoding", "identity")
            }
            val code = connection.responseCode
            if (code !in 200..299) return null
            var read = 0L
            val started = SystemClock.elapsedRealtime()
            connection.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (read < PROBE_BYTES) {
                    val count = input.read(buffer, 0, minOf(buffer.size.toLong(), PROBE_BYTES - read).toInt())
                    if (count < 0) break
                    read += count
                }
            }
            val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
            if (read <= 0L) null else read * 1000L / elapsed
        } catch (e: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }
}