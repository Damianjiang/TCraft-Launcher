package top.tcraft.launcher

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Properties
import java.util.zip.ZipFile

// Thrown when an imported package fails validation; reason is a lang table key.
class PluginException(val reason: String, val detail: String = "") : Exception(reason)

internal object PluginLimits {
    const val MAX_ZIP_BYTES = 2_097_152L
    const val MAX_UNPACKED_BYTES = 2_097_152L
    const val MAX_ENTRIES = 256
    const val MAX_PAGE_JSON_BYTES = 65_536
    const val MAX_IMAGE_BYTES = 524_288
    const val MAX_WIDGETS = 200
    const val MAX_DEPTH = 5
    const val MAX_TEXT = 2000
    const val MAX_SOURCE_BYTES = 512 * 1024
    const val MAX_STORE_BYTES = 65_536
    const val CONNECT_TIMEOUT_MS = 8000
    const val READ_TIMEOUT_MS = 15000
    const val MAX_REDIRECTS = 3
    const val MIN_REFRESH_SECONDS = 60
    const val MAX_LIST_ITEMS = 50
    const val MAX_STATS_ITEMS = 6
    const val MAX_PAGES = 8
    const val MAX_COMMANDS = 16

    val ALLOWED_EXT = setOf("json", "png", "jpg", "jpeg", "webp", "gif", "txt")
    val IMAGE_EXTS = setOf("png", "jpg", "jpeg", "webp", "gif")
    val BLOCKED_EXT = setOf("jar", "class", "exe", "dll", "so", "bat", "sh")
    val TEXT_TONES = setOf("normal", "muted", "accent", "danger")
    val BUTTON_STYLES = setOf("normal", "primary", "danger")
    val HTTP_METHODS = setOf("GET", "POST")
    val PERMISSIONS = setOf("network", "storage", "clipboard", "openlink", "toast")
    val ACTION_PERMISSION = mapOf(
        "toast" to "toast",
        "copy" to "clipboard",
        "open" to "openlink",
        "goto" to null,
        "refresh" to null,
        "store.set" to "storage",
        "store.clear" to "storage",
        "http" to "network"
    )
}

data class PortablePageMeta(val id: String, val title: String, val file: String)

data class PortableCommand(val name: String, val description: String, val action: JSONObject)

data class PortablePlugin(
    val id: String,
    val displayName: String,
    val version: String,
    val author: String,
    val description: String,
    val api: Int,
    val icon: String,
    val permissions: List<String>,
    val pages: List<PortablePageMeta>,
    val commands: List<PortableCommand>,
    val desktopOnly: Boolean = false,
    val loadError: String = ""
)

data class PortablePage(
    val title: String,
    val subtitle: String,
    val sourceUrl: String?,
    val refresh: Int,
    val widgets: List<JSONObject>
)

private val ID_PATTERN = Regex("[A-Za-z0-9][A-Za-z0-9._-]{1,63}")
private val PAGE_ID_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,31}")
private val CMD_NAME_PATTERN = Regex("[a-z0-9][a-z0-9._-]{0,63}")
private val TEMPLATE_REGEX = Regex("""\{\{\s*([^}]+?)\s*\}\}""")

internal class StagedPackage(val entries: Map<String, ByteArray>, val manifest: PortablePlugin)

internal data class Inspection(
    val preview: PortablePlugin,
    val replaces: Boolean,
    internal val staged: StagedPackage,
    internal val temp: File
)

object PortablePlugins {
    var plugins by mutableStateOf<List<PortablePlugin>>(emptyList())
        private set

    fun rootDir(context: Context): File = File(context.filesDir, "plugins")

    private fun dataDir(context: Context, id: String): File =
        File(File(rootDir(context), ".data"), id)

    fun storeFile(context: Context, id: String): File =
        File(dataDir(context, id), "store.properties")

    fun reload(context: Context) {
        plugins = scan(context)
    }

    fun get(id: String): PortablePlugin? = plugins.firstOrNull { it.id == id }

    fun isEnabled(id: String): Boolean =
        LauncherPrefs.settingBool("Plugin.$id.enabled", false)

    fun setEnabled(id: String, enabled: Boolean) {
        LauncherPrefs.setSetting("Plugin.$id.enabled", enabled)
    }

    fun store(context: Context, id: String): PluginStore = PluginStore(storeFile(context, id))

    fun pluginRoot(context: Context, id: String): File = File(rootDir(context), id)

    // Inspect a picked zip without writing into the plugins directory.
    internal suspend fun inspect(context: Context, uri: Uri): Inspection = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "plugin-import-${System.currentTimeMillis()}.zip")
        copyUriLimited(context, uri, temp, PluginLimits.MAX_ZIP_BYTES)
        try {
            val staged = stageZip(temp)
            val replaces = get(staged.manifest.id) != null
            Inspection(staged.manifest, replaces, staged, temp)
        } catch (t: Throwable) {
            temp.delete()
            throw t
        }
    }

    internal suspend fun install(context: Context, inspection: Inspection) = withContext(Dispatchers.IO) {
        val root = rootDir(context)
        val id = inspection.preview.id
        val target = File(root, id)
        val nonce = java.util.UUID.randomUUID().toString().substring(0, 8)
        val staging = File(root, ".$id.installing-$nonce")
        val backup = File(root, ".$id.backup-$nonce")
        staging.mkdirs()
        try {
            inspection.staged.entries.forEach { (path, bytes) ->
                val out = File(staging, path).normalize()
                if (!out.path.startsWith(staging.normalize().path + File.separator)) {
                    throw PluginException("插件包包含不允许的文件类型")
                }
                out.parentFile?.mkdirs()
                FileOutputStream(out).use { it.write(bytes) }
            }
            val hadOld = target.exists()
            if (hadOld) moveDir(target, backup)
            try {
                moveDir(staging, target)
            } catch (e: Throwable) {
                if (hadOld) {
                    runCatching {
                        target.deleteRecursively()
                        moveDir(backup, target)
                    }
                }
                throw e
            }
            runCatching { backup.deleteRecursively() }
        } catch (e: Throwable) {
            runCatching { staging.deleteRecursively() }
            throw e
        }
        LauncherPrefs.setSetting("Plugin.$id.enabled", true)
        inspection.temp.delete()
        reload(context)
    }

    private fun moveDir(from: File, to: File) {
        if (from.renameTo(to)) return
        to.parentFile?.mkdirs()
        from.copyRecursively(to, overwrite = true)
        from.deleteRecursively()
    }

    fun resolveIconFile(context: Context, plugin: PortablePlugin): File? {
        val root = pluginRoot(context, plugin.id)
        val candidates = ArrayList<String>()
        if (plugin.icon.isNotBlank()) candidates.add(plugin.icon)
        candidates.add("icon.png")
        candidates.add("logo.png")
        for (candidate in candidates) {
            val file = File(root, candidate).normalize()
            if (file.isFile && file.path.startsWith(root.normalize().path + File.separator)) return file
        }
        return null
    }

    private val pageRefreshRegistry = mutableMapOf<String, () -> Unit>()

    fun registerPageRefresh(key: String, refresh: () -> Unit) {
        synchronized(pageRefreshRegistry) { pageRefreshRegistry[key] = refresh }
    }

    fun unregisterPageRefresh(key: String) {
        synchronized(pageRefreshRegistry) { pageRefreshRegistry.remove(key) }
    }

    fun refreshPage(pluginId: String, pageId: String) {
        val callback = synchronized(pageRefreshRegistry) { pageRefreshRegistry["$pluginId:$pageId"] }
        callback?.invoke()
    }

    internal suspend fun discard(inspection: Inspection) = withContext(Dispatchers.IO) {
        inspection.temp.delete()
    }

    fun delete(context: Context, id: String) {
        File(rootDir(context), id).deleteRecursively()
        LauncherPrefs.setSetting("Plugin.$id.enabled", false)
        reload(context)
    }

    fun loadPage(context: Context, plugin: PortablePlugin, page: PortablePageMeta): PortablePage? {
        val file = File(pluginRoot(context, plugin.id), page.file)
        val raw = runCatching { file.readBytes() }.getOrNull() ?: return null
        if (raw.size > PluginLimits.MAX_PAGE_JSON_BYTES) return null
        val json = runCatching { JSONObject(String(raw, Charsets.UTF_8)) }.getOrNull() ?: return null
        val widgets = json.optJSONArray("widgets") ?: JSONArray()
        val widgetList = (0 until widgets.length()).mapNotNull { widgets.optJSONObject(it) }
        val sourceObj = json.optJSONObject("source")
        if (sourceObj != null && ("network" !in plugin.permissions || !PluginHttp.isPublicUrl(sourceObj.optString("url")))) {
            return null
        }
        return PortablePage(
            title = localize(json.opt("title")),
            subtitle = localize(json.opt("subtitle")),
            sourceUrl = sourceObj?.optString("url")?.takeIf { it.isNotBlank() },
            refresh = json.optInt("refresh", 0),
            widgets = widgetList
        )
    }

    private fun scan(context: Context): List<PortablePlugin> {
        val root = rootDir(context).apply { mkdirs() }
        val dirs = root.listFiles()?.filter { it.isDirectory && it.name != ".data" }.orEmpty()
        return dirs.mapNotNull { loadInstalled(it) }
            .sortedWith(compareBy({ it.desktopOnly }, { it.displayName }))
    }

    private fun loadInstalled(dir: File): PortablePlugin? {
        val raw = runCatching { File(dir, "plugin.json").readText(Charsets.UTF_8) }.getOrNull()
            ?: return null
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val api = json.optInt("api", 0)
        if (api == 1) {
            return PortablePlugin(
                id = dir.name,
                displayName = localize(json.opt("name")).ifBlank { dir.name },
                version = json.optString("version"),
                author = json.optString("author"),
                description = "",
                api = 1,
                icon = json.optString("icon"),
                permissions = emptyList(),
                pages = emptyList(),
                commands = emptyList(),
                desktopOnly = true
            )
        }
        return runCatching { parseManifest(json) }.getOrElse {
            PortablePlugin(
                id = dir.name,
                displayName = dir.name,
                version = "",
                author = "",
                description = "",
                api = api,
                icon = "",
                permissions = emptyList(),
                pages = emptyList(),
                commands = emptyList(),
                loadError = it.message ?: "插件格式"
            )
        }
    }

    private fun copyUriLimited(context: Context, uri: Uri, target: File, limit: Long) {
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(target).use { output ->
                val buf = ByteArray(64 * 1024)
                var total = 0L
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    total += n
                    if (total > limit) throw PluginException("插件包超过 2MB 上限")
                    output.write(buf, 0, n)
                }
            }
        } ?: throw PluginException("无法读取插件包")
    }

    private fun stageZip(zipFile: File): StagedPackage {
        val zip = ZipFile(zipFile)
        val entries = LinkedHashMap<String, ByteArray>()
        var unpacked = 0L
        zip.use { archive ->
            val names = archive.entries().toList()
            if (names.size > PluginLimits.MAX_ENTRIES) throw PluginException("插件包文件过多")
            val normalized = names.map { entry ->
                entry to requireSafeName(entry.name)
            }
            val sharedPrefix = sharedPrefix(normalized.map { it.second })
            for ((entry, rawName) in normalized) {
                if (sharedPrefix.isNotEmpty() && rawName != sharedPrefix && !rawName.startsWith("$sharedPrefix/")) {
                    throw PluginException("插件包包含不允许的文件类型")
                }
                val name = stripPrefix(rawName, sharedPrefix)
                if (entry.isDirectory) continue
                val ext = name.substringAfterLast('.', "").lowercase()
                if (ext in PluginLimits.BLOCKED_EXT || ext !in PluginLimits.ALLOWED_EXT) {
                    throw PluginException("插件包包含不允许的文件类型")
                }
                val bytes = archive.getInputStream(entry).use { it.readBytes() }
                unpacked += bytes.size
                if (unpacked > PluginLimits.MAX_UNPACKED_BYTES) {
                    throw PluginException("解压后超过 2MB 上限")
                }
                if (entries.containsKey(name)) throw PluginException("插件包包含不允许的文件类型")
                if (ext in PluginLimits.IMAGE_EXTS && bytes.size > PluginLimits.MAX_IMAGE_BYTES) {
                    throw PluginException("插件包包含不允许的文件类型")
                }
                entries[name] = bytes
            }
        }
        val manifestBytes = entries["plugin.json"] ?: throw PluginException("插件格式")
        val manifestJson = runCatching {
            JSONObject(String(manifestBytes, Charsets.UTF_8))
        }.getOrElse { throw PluginException("插件格式") }
        val manifest = parseManifest(manifestJson)
        validatePackagePages(manifest, entries)
        return StagedPackage(entries, manifest)
    }

    private fun requireSafeName(raw: String): String {
        val clean = raw.replace('\\', '/').trimStart('/')
        val segments = clean.split('/')
        for (segment in segments) {
            if (segment == ".." || segment == "." || segment.isBlank()) {
                throw PluginException("插件包包含不允许的文件类型")
            }
        }
        return clean
    }

    private fun sharedPrefix(paths: List<String>): String {
        if (paths.isEmpty()) return ""
        val first = paths.first().substringBefore('/')
        if (first.isEmpty()) return ""
        if (paths.all { it == first || it.startsWith("$first/") }) return first
        return ""
    }

    private fun stripPrefix(name: String, prefix: String): String {
        if (prefix.isEmpty()) return name
        return name.removePrefix("$prefix/")
    }

    private fun parseManifest(json: JSONObject): PortablePlugin {
        val id = json.optString("id")
        if (!ID_PATTERN.matches(id) || id.length !in 2..64) throw PluginException("插件格式")
        if (json.has("main")) throw PluginException("插件格式")
        val version = json.optString("version").trim()
        if (version.isEmpty()) throw PluginException("插件格式")
        val name = localize(json.opt("name"))
        if (name.isEmpty()) throw PluginException("插件格式")
        val api = json.optInt("api", 0)
        if (api != 2) throw PluginException("插件格式")
        val author = json.optString("author").ifBlank { "TCraftLauncher 开发组" }
        val description = localize(json.opt("description"))
        val icon = json.optString("icon")
        val permissionList = json.optJSONArray("permissions")?.let { arr ->
            (0 until arr.length()).map { arr.optString(it) }
        } ?: emptyList()
        val unknownPerm = permissionList.firstOrNull { it !in PluginLimits.PERMISSIONS }
        if (unknownPerm != null) throw PluginException("未声明权限：", unknownPerm)
        val permSet = permissionList.toSet()

        val pagesArr = json.optJSONArray("pages") ?: throw PluginException("插件格式")
        if (pagesArr.length() !in 1..PluginLimits.MAX_PAGES) throw PluginException("插件格式")
        val pages = ArrayList<PortablePageMeta>()
        for (i in 0 until pagesArr.length()) {
            val pageObj = pagesArr.optJSONObject(i) ?: throw PluginException("插件格式")
            val pageId = pageObj.optString("id")
            if (!PAGE_ID_PATTERN.matches(pageId)) throw PluginException("插件格式")
            val file = pageObj.optString("file")
            if (file.isBlank()) throw PluginException("插件格式")
            pages.add(PortablePageMeta(pageId, localize(pageObj.opt("title")), file))
        }
        if (pages.map { it.id }.distinct().size != pages.size) throw PluginException("插件格式")

        val cmdArr = json.optJSONArray("commands") ?: JSONArray()
        if (cmdArr.length() > PluginLimits.MAX_COMMANDS) throw PluginException("插件格式")
        val commands = ArrayList<PortableCommand>()
        for (i in 0 until cmdArr.length()) {
            val cmdObj = cmdArr.optJSONObject(i) ?: throw PluginException("插件格式")
            val cmdName = cmdObj.optString("name")
            if (!CMD_NAME_PATTERN.matches(cmdName)) throw PluginException("插件格式")
            val action = cmdObj.optJSONObject("action") ?: throw PluginException("插件格式")
            validateAction(action, permSet)
            commands.add(PortableCommand(cmdName, localize(cmdObj.opt("description")), action))
        }
        if (commands.map { it.name }.distinct().size != commands.size) throw PluginException("插件格式")

        return PortablePlugin(
            id = id,
            displayName = name,
            version = version,
            author = author,
            description = description,
            api = api,
            icon = icon,
            permissions = permissionList,
            pages = pages,
            commands = commands
        )
    }

    private fun validatePackagePages(manifest: PortablePlugin, entries: Map<String, ByteArray>) {
        for (page in manifest.pages) {
            val bytes = entries[page.file] ?: throw PluginException("页面文件缺失")
            if (bytes.size > PluginLimits.MAX_PAGE_JSON_BYTES) throw PluginException("页面格式无效")
            val json = runCatching {
                JSONObject(String(bytes, Charsets.UTF_8))
            }.getOrElse { throw PluginException("页面格式无效") }
            val source = json.optJSONObject("source")
            if (source != null && manifest.permissions.none { it == "network" }) {
                throw PluginException("未声明权限：", "network")
            }
            if (source != null && !PluginHttp.isPublicUrl(source.optString("url"))) {
                throw PluginException("不允许的地址")
            }
            val refresh = json.optInt("refresh", 0)
            if (refresh != 0 && refresh < PluginLimits.MIN_REFRESH_SECONDS) {
                throw PluginException("页面格式无效")
            }
            val widgets = json.optJSONArray("widgets") ?: JSONArray()
            validateWidgets(widgets, 1, manifest.permissions.toSet())
            validateImages(widgets, entries)
            validateStrings(json)
        }
        val iconBytes = entries[manifest.icon]
        if (iconBytes != null && iconBytes.size > PluginLimits.MAX_IMAGE_BYTES) {
            throw PluginException("插件包包含不允许的文件类型")
        }
    }

    private fun validateWidgets(widgets: JSONArray, depth: Int, permissions: Set<String>) {
        if (depth > PluginLimits.MAX_DEPTH) throw PluginException("页面格式无效")
        if (depth == 1 && widgets.length() == 0) throw PluginException("页面格式无效")
        if (widgets.length() > PluginLimits.MAX_WIDGETS) throw PluginException("页面格式无效")
        if (depth == 1 && countWidgets(widgets) > PluginLimits.MAX_WIDGETS) throw PluginException("页面格式无效")
        for (i in 0 until widgets.length()) {
            val widget = widgets.optJSONObject(i) ?: throw PluginException("页面格式无效")
            validateWidget(widget, depth, permissions)
        }
    }

    // cap the whole page, not just a single widget array
    private fun countWidgets(widgets: JSONArray): Int {
        var count = 0
        for (i in 0 until widgets.length()) {
            count++
            count += countWidgets(widgets.optJSONObject(i)?.optJSONArray("widgets") ?: JSONArray())
        }
        return count
    }

    private fun validateImages(widgets: JSONArray, entries: Map<String, ByteArray>) {
        for (i in 0 until widgets.length()) {
            val widget = widgets.optJSONObject(i) ?: continue
            if (widget.optString("type") == "image") {
                val src = widget.optString("src")
                val bytes = entries[src] ?: throw PluginException("页面文件缺失")
                if (bytes.size > PluginLimits.MAX_IMAGE_BYTES) throw PluginException("插件包包含不允许的文件类型")
            }
            validateImages(widget.optJSONArray("widgets") ?: JSONArray(), entries)
        }
    }

    private fun validateWidget(widget: JSONObject, depth: Int, permissions: Set<String>) {
        when (widget.optString("type")) {
            "heading" -> Unit
            "text" -> {
                val tone = widget.optString("tone", "normal")
                if (tone !in PluginLimits.TEXT_TONES) throw PluginException("页面格式无效")
                val size = widget.optDouble("size", 13.0)
                if (size < 11 || size > 24) throw PluginException("页面格式无效")
            }
            "card" -> {
                val nested = widget.optJSONArray("widgets") ?: JSONArray()
                validateWidgets(nested, depth + 1, permissions)
            }
            "stats" -> {
                val items = widget.optJSONArray("items") ?: JSONArray()
                if (items.length() > PluginLimits.MAX_STATS_ITEMS) throw PluginException("页面格式无效")
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: throw PluginException("页面格式无效")
                    checkLocalized(item.opt("label"))
                    checkLocalized(item.opt("value"))
                }
            }
            "list" -> {
                val source = widget.optString("source")
                if (!source.startsWith("source.")) throw PluginException("页面格式无效")
            }
            "buttons" -> {
                val items = widget.optJSONArray("items") ?: JSONArray()
                for (i in 0 until items.length()) {
                    val item = items.optJSONObject(i) ?: throw PluginException("页面格式无效")
                    val style = item.optString("style", "normal")
                    if (style !in PluginLimits.BUTTON_STYLES) throw PluginException("页面格式无效")
                    val action = item.optJSONObject("action") ?: throw PluginException("页面格式无效")
                    validateAction(action, permissions)
                }
            }
            "image" -> {
                val height = widget.optDouble("height", 120.0)
                if (height < 40 || height > 240) throw PluginException("页面格式无效")
            }
            "input" -> {
                val inputId = widget.optString("id")
                if (!Regex("[a-z0-9_]{1,32}").matches(inputId)) throw PluginException("页面格式无效")
                widget.optJSONObject("submit")?.let { validateAction(it, permissions) }
            }
            "divider", "space" -> {
                if (widget.optString("type") == "space") {
                    val height = widget.optDouble("height", 12.0)
                    if (height < 4 || height > 40) throw PluginException("页面格式无效")
                }
            }
            else -> throw PluginException("页面格式无效")
        }
    }

    private fun checkLocalized(value: Any?) {
        when (value) {
            null -> Unit
            is String -> if (value.length > PluginLimits.MAX_TEXT) throw PluginException("页面格式无效")
            is JSONObject -> value.keys().forEach { checkLocalized(value[it]) }
            else -> Unit
        }
    }

    private fun validateAction(action: JSONObject, permissions: Set<String>) {
        val type = action.optString("type")
        val required = PluginLimits.ACTION_PERMISSION[type]
            ?: throw PluginException("不允许的动作：", type)
        if ((type == "open" || type == "http") && !PluginHttp.isPublicUrl(action.optString("url"))) {
            throw PluginException("不允许的地址")
        }
        if (type == "http") {
            val method = action.optString("method", "GET").uppercase().ifBlank { "GET" }
            if (method !in PluginLimits.HTTP_METHODS) throw PluginException("页面格式无效")
            if (action.has("store") && "storage" !in permissions) {
                throw PluginException("未声明权限：", "storage")
            }
        }
        if (type == "store.set" && action.optString("key").isBlank()) {
            throw PluginException("页面格式无效")
        }
        if (required !in permissions) {
            throw PluginException("未声明权限：", required)
        }
    }

    private fun validateStrings(any: Any?) {
        when (any) {
            is JSONObject -> any.keys().forEach { validateStrings(any[it]) }
            is JSONArray -> for (i in 0 until any.length()) validateStrings(any.opt(i))
            is String -> if (any.length > PluginLimits.MAX_TEXT) throw PluginException("页面格式无效")
        }
    }

    internal fun localize(value: Any?): String {
        if (value == null) return ""
        if (value is String) return value
        if (value !is JSONObject) return ""
        val preferred = when (Lang.activeMode()) {
            1 -> "en"
            2 -> "zh_TW"
            else -> "zh_CN"
        }
        listOf(preferred, "zh_CN", "zh_TW", "en").distinct().forEach { key ->
            val candidate = value.optString(key)
            if (candidate.isNotBlank()) return candidate
        }
        return ""
    }
}

class PluginStore(private val file: File) {
    private val props = Properties()

    init {
        runCatching { file.inputStream().use { props.load(it) } }
    }

    fun get(key: String): String = props.getProperty(key).orEmpty()

    fun snapshot(): Map<String, String> =
        props.entries.associate { (k, v) -> k.toString() to v.toString() }

    fun set(key: String, value: String) {
        if (key.isBlank()) return
        val old = props.getProperty(key)
        val candidate = Properties()
        snapshot().forEach { (k, v) -> candidate.setProperty(k, v) }
        candidate.setProperty(key, value)
        if (serializedSize(candidate) > PluginLimits.MAX_STORE_BYTES) {
            throw PluginException("插件存储已满")
        }
        props.setProperty(key, value)
        try {
            persist()
        } catch (e: Throwable) {
            if (old == null) props.remove(key) else props.setProperty(key, old)
            throw e
        }
    }

    fun clear(key: String?) {
        val before = snapshot()
        if (key == null) props.clear() else props.remove(key)
        try {
            persist()
        } catch (e: Throwable) {
            props.clear()
            before.forEach { (k, v) -> props.setProperty(k, v) }
            throw e
        }
    }

    private fun persist() {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, "store-${System.currentTimeMillis()}.tmp")
        FileOutputStream(temp).use { props.store(it, null) }
        if (!temp.renameTo(file)) {
            file.deleteRecursively()
            if (!temp.renameTo(file)) throw PluginException("插件存储已满")
        }
    }

    private fun serializedSize(p: Properties): Int =
        p.entries.sumOf { (k, v) ->
            k.toString().toByteArray(Charsets.UTF_8).size + v.toString().toByteArray(Charsets.UTF_8).size
        }
}

object PluginHttp {
    private val ua = "TCraft-Launcher-Android/${BuildConfig.VERSION_NAME}"

    fun fetch(url: String): String = request("GET", url, null)

    fun request(method: String, url: String, body: String?): String {
        validateUrl(url)
        var current = url
        var redirects = 0
        while (true) {
            val connection = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = PluginLimits.CONNECT_TIMEOUT_MS
                readTimeout = PluginLimits.READ_TIMEOUT_MS
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", ua)
                requestMethod = method.uppercase().ifBlank { "GET" }
            }
            if (!body.isNullOrBlank()) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            try {
                val code = connection.responseCode
                if (code in 300..399) {
                    redirects++
                    if (redirects > PluginLimits.MAX_REDIRECTS) throw PluginException("网络请求失败")
                    val location = connection.getHeaderField("Location")
                        ?: throw PluginException("不允许的地址")
                    current = URL(URL(current), location).toString()
                    validateUrl(current)
                    continue
                }
                if (code !in 200..299) throw PluginException("网络请求失败")
                val bytes = connection.inputStream.use { readLimited(it, PluginLimits.MAX_SOURCE_BYTES) }
                return String(bytes, Charsets.UTF_8)
            } finally {
                connection.disconnect()
            }
        }
    }

    private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray {
        val buf = ByteArray(64 * 1024)
        val out = java.io.ByteArrayOutputStream()
        while (true) {
            val n = input.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > limit) throw PluginException("网络请求失败")
        }
        return out.toByteArray()
    }

    fun isPublicUrl(url: String): Boolean {
        val parsed = runCatching { URL(url) }.getOrNull() ?: return false
        if (parsed.protocol != "http" && parsed.protocol != "https") return false
        if (parsed.userInfo != null) return false
        val host = parsed.host ?: return false
        return host.isNotBlank()
    }

    private fun validateUrl(url: String) {
        if (!isPublicUrl(url)) throw PluginException("不允许的地址")
    }
}

class TemplateCtx(
    private val source: Any?,
    private val body: String,
    private val store: Map<String, String>,
    private val inputs: Map<String, String>,
    private val plugin: PortablePlugin
) {
    fun render(raw: String?): String {
        if (raw == null) return ""
        val out = TEMPLATE_REGEX.replace(raw) { match ->
            resolve(match.groupValues[1].trim())
        }
        return out.take(PluginLimits.MAX_TEXT)
    }

    private fun resolve(expr: String): String {
        val parts = expr.split('.')
        if (parts.isEmpty()) return ""
        return when (parts[0]) {
            "body" -> body.take(4096)
            "plugin" -> when (parts.getOrNull(1)) {
                "name" -> plugin.displayName
                "version" -> plugin.version
                else -> ""
            }
            "launcher" -> if (parts.getOrNull(1) == "version") BuildConfig.VERSION_NAME else ""
            "store" -> store[parts.getOrNull(1).orEmpty()].orEmpty()
            "input" -> inputs[parts.getOrNull(1).orEmpty()].orEmpty()
            "source" -> resolvePath(source, parts.drop(1))
            "item" -> resolvePath(source, parts.drop(1))
            else -> ""
        }
    }

    private fun resolvePath(root: Any?, parts: List<String>): String {
        var current: Any? = root
        for (part in parts) {
            current = when (current) {
                is JSONObject -> current.opt(part)
                is JSONArray -> current.opt(part.toIntOrNull() ?: -1)
                else -> return ""
            } ?: return ""
        }
        return stringify(current)
    }

    private fun stringify(value: Any?): String = when (value) {
        null -> ""
        is JSONObject, is JSONArray -> value.toString()
        is Boolean -> value.toString()
        is Number -> value.toString()
        else -> value.toString()
    }
}
