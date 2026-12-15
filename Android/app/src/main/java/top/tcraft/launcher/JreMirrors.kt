package top.tcraft.launcher

import android.os.SystemClock
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorCompletionService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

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
    private const val PROBE_BYTES = 16 * 1024
    private const val CONNECT_TIMEOUT_MS = 2500
    private const val READ_TIMEOUT_MS = 3000
    private const val MEASURE_BUDGET_MS = 8000L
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

    // One node probe: latency is time to the first body byte, speed is measured over
    // a small ranged read. Both stay null when the node is unreachable.
    data class NodeResult(
        val latencyMs: Long? = null,
        val speedBps: Long? = null,
        val error: String? = null
    ) {
        val reachable: Boolean get() = latencyMs != null
    }

    @Volatile
    private var cache: List<String>? = null

    @Volatile
    private var cacheAt = 0L

    @Volatile
    var lastResults: Map<String, NodeResult> = emptyMap()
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

    fun fastest(results: Map<String, NodeResult> = lastResults): String? =
        results.filterValues { it.reachable }
            .entries
            .minWithOrNull(compareBy({ it.value.latencyMs ?: Long.MAX_VALUE }, { -(it.value.speedBps ?: 0L) }))
            ?.key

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
            ranked.take(6).forEach { label ->
                nodes.firstOrNull { it.label == label }?.let { out.add(it.url(version, name)) }
            }
            // A node that answered the probe is a better first try, but keep the
            // untested ones as fallback when the measured list is short.
            if (ranked.size < 4) nodes.forEach { out.add(it.url(version, name)) }
        } else {
            nodes.forEach { out.add(it.url(version, name)) }
        }
        if (custom != null) out.add(custom)
        return out.toList()
    }

    @Synchronized
    private fun rankedLabels(version: String, name: String, abi: String, onStage: (String) -> Unit): List<String> {
        val cached = cache
        if (cached != null && SystemClock.elapsedRealtime() - cacheAt < CACHE_MS) return cached
        onStage("正在测速下载节点…")
        val results = measureAll(version, name, abi) { done, total, label, result ->
            onStage("节点测速 $done/$total · $label · ${result.label()}")
        }
        lastResults = results
        val ranked = results.filterValues { it.reachable }
            .entries
            .sortedWith(compareBy({ it.value.latencyMs ?: Long.MAX_VALUE }, { -(it.value.speedBps ?: 0L) }))
            .map { it.key }
        cache = ranked.ifEmpty { nodes.map { it.label } }
        cacheAt = SystemClock.elapsedRealtime()
        return ranked
    }

    fun speedTest(
        version: String,
        name: String,
        abi: String,
        onProgress: ((Int, Int, String, NodeResult) -> Unit)? = null
    ): Map<String, NodeResult> {
        val results = measureAll(version, name, abi, onProgress)
        lastResults = results
        cache = results.filterValues { it.reachable }
            .entries
            .sortedWith(compareBy({ it.value.latencyMs ?: Long.MAX_VALUE }, { -(it.value.speedBps ?: 0L) }))
            .map { it.key }
        cacheAt = SystemClock.elapsedRealtime()
        return results
    }

    private fun measureAll(
        version: String,
        name: String,
        abi: String,
        onProgress: ((Int, Int, String, NodeResult) -> Unit)? = null
    ): Map<String, NodeResult> {
        val targets = LinkedHashMap<String, String>()
        nodes.forEach { targets[it.label] = it.url(version, name) }
        customUrl(version, name)?.let { targets[LABEL_CUSTOM] = it }
        val total = targets.size
        if (total == 0) return emptyMap()

        val results = LinkedHashMap<String, NodeResult>()
        val threads = Executors.newFixedThreadPool(minOf(8, total)) { runnable ->
            Thread(runnable, "tcl-jre-probe").apply { isDaemon = true }
        }
        val completion = ExecutorCompletionService<Pair<String, NodeResult>>(threads)
        targets.forEach { (label, url) ->
            completion.submit(Callable { label to probe(url) })
        }
        val deadline = SystemClock.elapsedRealtime() + MEASURE_BUDGET_MS
        var done = 0
        while (done < total) {
            val remaining = deadline - SystemClock.elapsedRealtime()
            if (remaining <= 0L) break
            val future = completion.poll(remaining, TimeUnit.MILLISECONDS) ?: break
            val pair = runCatching { future.get() }.getOrElse {
                null
            } ?: continue
            results[pair.first] = pair.second
            done++
            onProgress?.invoke(done, total, pair.first, pair.second)
        }
        threads.shutdownNow()
        targets.keys.forEach { label ->
            if (!results.containsKey(label)) {
                val result = NodeResult(error = "timeout")
                results[label] = result
                done++
                onProgress?.invoke(done, total, label, result)
            }
        }
        return targets.keys.associateWith { results[it] ?: NodeResult(error = "timeout") }
    }

    // Range probe. Latency covers connect, TLS and response headers plus the first
    // byte, which is what actually decides how fast a download can start.
    private fun probe(url: String): NodeResult {
        var connection: HttpURLConnection? = null
        return try {
            connection = NetworkSettings.connection(URL(url)).apply {
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                setRequestProperty("Range", "bytes=0-${PROBE_BYTES - 1}")
                setRequestProperty("Accept-Encoding", "identity")
            }
            val started = SystemClock.elapsedRealtime()
            val code = connection.responseCode
            if (code !in 200..299) return NodeResult(error = "HTTP $code")
            var read = 0L
            var firstByte = 0L
            connection.inputStream.use { input ->
                val buffer = ByteArray(8 * 1024)
                val first = input.read(buffer)
                if (first < 0) return NodeResult(error = "empty")
                firstByte = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
                read += first
                while (read < PROBE_BYTES) {
                    val count = input.read(buffer, 0, minOf(buffer.size.toLong(), PROBE_BYTES - read).toInt())
                    if (count < 0) break
                    read += count
                }
            }
            val elapsed = (SystemClock.elapsedRealtime() - started).coerceAtLeast(1L)
            NodeResult(
                latencyMs = firstByte,
                speedBps = if (read > 0L) read * 1000L / elapsed else null
            )
        } catch (e: Exception) {
            NodeResult(error = e.javaClass.simpleName)
        } finally {
            connection?.disconnect()
        }
    }

    fun NodeResult.label(): String = when {
        latencyMs != null -> "$latencyMs ms"
        error == "timeout" -> "超时"
        error == null -> "不可用"
        else -> error ?: "不可用"
    }
}