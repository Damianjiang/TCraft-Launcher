package top.tcraft.launcher

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

// Left folder list. Instances belong to one game directory; switching the
// directory filters the list. Folders are referenced in place, not copied.
object GameFolders {
    data class Folder(val name: String, val path: String)

    var folders by mutableStateOf<List<Folder>>(emptyList())
        private set
    var current by mutableStateOf("")
        private set

    private var initialized = false

    fun init(context: Context) {
        if (initialized) {
            refresh(context)
            return
        }
        initialized = true
        folders = readFolders()
        refresh(context)
        // Older builds stored only GameRoot and instances; add their actual folders.
        val extra = InstanceStore.instances
            .map { it.gameDir }
            .filter { it.isNotBlank() }
            .distinct()
            .filter { path -> folders.none { samePath(it.path, path) } }
            .map { path -> Folder(nameFor(context, File(path)), normalize(File(path))) }
        if (extra.isNotEmpty()) {
            folders = folders + extra
            persist()
        }
    }

    // Keep manual folders when the storage location changes.
    fun refresh(context: Context) {
        val root = GamePaths.root(context)
        val path = normalize(root)
        if (path.isBlank()) return
        val known = folders.firstOrNull { samePath(it.path, path) }
        if (known == null) {
            folders = folders + Folder(nameFor(context, root), path)
        }
        current = path
        persist()
    }

    // Add an existing game directory and switch to it without copying files.
    fun add(context: Context, directory: File): File? {
        val target = resolveGameDir(directory) ?: return null
        val path = normalize(target)
        if (path.isBlank()) return null
        if (folders.none { samePath(it.path, path) }) {
            folders = folders + Folder(nameFor(context, target), path)
        }
        select(context, path)
        return target
    }

    fun select(context: Context, path: String) {
        val clean = normalize(File(path))
        if (clean.isBlank()) return
        current = clean
        val defaultPath = normalize(GamePaths.defaultRoot(context))
        LauncherPrefs.setSetting("GameRoot", if (samePath(clean, defaultPath)) "" else clean)
        persist()
    }

    fun contains(path: String): Boolean {
        val clean = normalize(File(path))
        return clean.isNotBlank() && folders.any { samePath(it.path, clean) }
    }

    fun belongsTo(gameDir: String, folderPath: String = current): Boolean {
        if (gameDir.isBlank() || folderPath.isBlank()) return true
        val instance = runCatching { File(gameDir).canonicalFile }.getOrNull() ?: return false
        val folder = runCatching { File(folderPath).canonicalFile }.getOrNull() ?: return false
        if (instance == folder) return true
        val relative = runCatching {
            folder.toPath().relativize(instance.toPath()).toString().replace('\\', '/')
        }.getOrNull() ?: return false
        return relative.startsWith("instances/") || relative == "instances"
    }

    fun nameFor(context: Context, file: File): String {
        val path = normalize(file)
        val defaultPath = normalize(GamePaths.defaultRoot(context))
        if (samePath(path, defaultPath)) return "我的世界"
        return file.name.ifBlank { "游戏目录" }
    }

    fun resolveGameDir(path: File): File? {
        if (!path.isDirectory) return null
        if (File(path, "versions").isDirectory) return path
        val nested = File(path, ".minecraft")
        if (File(nested, "versions").isDirectory) return nested
        if (path.name.equals(".minecraft", ignoreCase = true)) return path
        if (File(path, "options.txt").isFile ||
            File(path, "launcher_profiles.json").isFile ||
            File(path, "mods").isDirectory ||
            File(path, "saves").isDirectory
        ) return path
        return null
    }

    private fun readFolders(): List<Folder> {
        val raw = LauncherPrefs.settingString("GameFoldersJson")
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val path = normalize(File(item.optString("path")))
                if (path.isBlank()) return@mapNotNull null
                Folder(item.optString("name").ifBlank { File(path).name }, path)
            }.distinctBy { normalize(File(it.path)) }
        }.getOrDefault(emptyList())
    }

    private fun persist() {
        val array = JSONArray()
        folders.forEach { folder ->
            array.put(JSONObject().put("name", folder.name).put("path", folder.path))
        }
        LauncherPrefs.setSetting("GameFoldersJson", array.toString())
    }

    private fun normalize(file: File): String =
        runCatching { file.absoluteFile.normalize().absolutePath }.getOrDefault("")

    private fun samePath(a: String, b: String): Boolean {
        if (a.isBlank() || b.isBlank()) return false
        val left = runCatching { File(a).canonicalFile }.getOrNull() ?: return false
        val right = runCatching { File(b).canonicalFile }.getOrNull() ?: return false
        return left == right
    }
}
