package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import top.tcraft.launcher.model.Instance
import java.io.File

object InstanceStore {
    var instances by mutableStateOf<List<Instance>>(emptyList())
        private set

    var selected by mutableStateOf<Instance?>(null)
        private set

    private var prefs: SharedPreferences? = null

    fun init(context: Context) {
        if (prefs != null) return
        prefs = context.getSharedPreferences("tcl_launcher", Context.MODE_PRIVATE)
        load()
    }

    fun reload() {
        selected = null
        instances = emptyList()
        load()
    }

    fun select(instance: Instance) {
        val current = instances.firstOrNull { it.name == instance.name } ?: return
        selected = current
        prefs?.edit()?.putInt("SelectedInstance", instances.indexOf(current))?.apply()
    }

    fun rename(instance: Instance, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty()) return false
        val index = indexOf(instance)
        if (index < 0 || instances.any { it.name == clean }) return false
        val old = instances[index]
        if (!InstancePaths.renameData(old, clean)) return false
        InstanceConfig.rename(old.name, clean)
        val oldName = old.name
        val next = instances.toMutableList()
        next[index] = next[index].copy(name = clean)
        instances = next
        if (selected?.name == oldName) selected = next[index]
        persist()
        return true
    }

    fun toggleFavorite(instance: Instance) {
        val index = indexOf(instance)
        if (index < 0) return
        val next = instances.toMutableList()
        next[index] = next[index].copy(favorite = !next[index].favorite)
        instances = next
        if (selected?.name == instance.name) selected = next[index]
        persist()
    }

    fun updateIcon(instance: Instance, icon: Int) {
        val index = indexOf(instance)
        if (index < 0) return
        val next = instances.toMutableList()
        next[index] = next[index].copy(icon = icon)
        instances = next
        if (selected?.name == instance.name) selected = next[index]
        persist()
    }

    fun updateCustomIcon(instance: Instance, path: String) {
        val index = indexOf(instance)
        if (index < 0) return
        val next = instances.toMutableList()
        next[index] = next[index].copy(customIcon = path.trim())
        instances = next
        if (selected?.name == instance.name) selected = next[index]
        persist()
    }

    fun updateColor(instance: Instance, colorTag: Int) {
        val index = indexOf(instance)
        if (index < 0) return
        val next = instances.toMutableList()
        next[index] = next[index].copy(colorTag = colorTag)
        instances = next
        if (selected?.name == instance.name) selected = next[index]
        persist()
    }

    fun updateCollection(instance: Instance, collection: String) {
        val index = indexOf(instance)
        if (index < 0) return
        val next = instances.toMutableList()
        next[index] = next[index].copy(collection = collection.trim())
        instances = next
        if (selected?.name == instance.name) selected = next[index]
        persist()
    }

    fun renameCollection(oldName: String, newName: String) {
        val cleanOld = oldName.trim()
        val cleanNew = newName.trim()
        if (cleanOld.isBlank() || cleanNew.isBlank()) return
        instances = instances.map {
            if (it.collection == cleanOld) it.copy(collection = cleanNew) else it
        }
        persist()
    }

    fun deleteCollection(name: String) {
        val clean = name.trim()
        if (clean.isBlank()) return
        instances = instances.map {
            if (it.collection == clean) it.copy(collection = "") else it
        }
        persist()
    }

    fun duplicate(instance: Instance, newName: String): Boolean {
        val clean = newName.trim()
        if (clean.isEmpty() || instances.any { it.name == clean }) return false
        InstanceConfig.duplicate(instance.name, clean)
        InstancePaths.duplicateData(instance, clean)
        val copy = instance.copy(name = clean, favorite = false)
        instances = instances + copy
        persist()
        return true
    }

    fun syncInstalled(gameRoot: String) {
        val root = File(gameRoot)
        val versions = File(root, "versions").listFiles()?.filter { it.isDirectory }.orEmpty()
        var changed = false
        for (dir in versions) {
            val jsonFile = File(dir, "${dir.name}.json")
            if (!jsonFile.isFile) continue
            if (instances.any { it.version == dir.name && sameFolder(it.gameDir, gameRoot) }) continue
            val json = runCatching { JSONObject(jsonFile.readText()) }.getOrNull() ?: continue
            val id = json.optString("id").ifBlank { dir.name }
            val lower = id.lowercase()
            val loader = when {
                lower.contains("neoforge") -> "NeoForge"
                lower.contains("forge") -> "Forge"
                lower.contains("quilt") -> "Quilt"
                lower.contains("legacyfabric") || lower.contains("legacy-fabric") -> "LegacyFabric"
                lower.contains("fabric") -> "Fabric"
                else -> "Vanilla"
            }
            val display = uniqueName(id, root)
            addInstalled(display, id, loader, "本地导入", gameRoot)
            changed = true
        }
        if (changed) persist()
    }

    private fun sameFolder(first: String, second: String): Boolean = runCatching {
        File(first).canonicalFile == File(second).canonicalFile
    }.getOrDefault(false)

    // Keep the same version name in two game folders from overwriting each other.
    private fun uniqueName(version: String, root: File): String {
        if (instances.none { it.name == version }) return version
        val folderName = root.name.ifBlank { "游戏目录" }
        var candidate = "$version · $folderName"
        var index = 2
        while (instances.any { it.name == candidate }) {
            candidate = "$version · $folderName $index"
            index++
        }
        return candidate
    }

    fun addInstalled(name: String, version: String, loader: String, subtitle: String, gameDir: String) {
        val clean = name.trim().ifEmpty { version }
        val existing = instances.indexOfFirst { it.name == clean }
        val installed = Instance(
            name = clean,
            version = version,
            loader = loader,
            icon = R.drawable.grass,
            lastPlayed = "尚未启动",
            favorite = false,
            subtitle = subtitle,
            gameDir = gameDir,
            installedAt = System.currentTimeMillis()
        )
        val next = instances.toMutableList()
        if (existing >= 0) next[existing] = installed else next.add(installed)
        instances = next
        selected = installed
        persist()
        if (existing < 0 && LauncherPrefs.settingInt("LaunchIsolation", 4) > 0) {
            InstancePaths.setIsolation(installed, true)
        }
    }

    fun markPlayed(instance: Instance) {
        val index = indexOf(instance)
        if (index < 0) return
        val next = instances.toMutableList()
        next[index] = next[index].copy(
            lastPlayed = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.CHINA)
                .format(java.util.Date())
        )
        instances = next
        if (selected?.name == instance.name) selected = next[index]
        persist()
    }

    fun deleteData(instance: Instance): Boolean {
        if (!InstanceConfig.isolation(instance.name)) return false
        val root = runCatching { InstancePaths.dataDir(instance) }.getOrNull() ?: return false
        if (root.absolutePath.isBlank()) return false
        val base = runCatching { File(InstancePaths.root(instance), "instances") }.getOrNull() ?: return false
        // Resolve symlinks and lexical dots before checking the prefix
        val inside = runCatching {
            root.canonicalFile.toPath().startsWith(base.canonicalFile.toPath())
        }.getOrDefault(false)
        if (!inside) {
            AppLog.log("InstanceStore", "拒绝删除越界目录：${root.absolutePath}")
            return false
        }
        return runCatching { root.deleteRecursively() }.getOrDefault(false)
    }

    fun remove(instance: Instance) {
        val index = indexOf(instance)
        if (index < 0) return
        val next = instances.toMutableList().apply { removeAt(index) }
        instances = next
        if (selected?.name == instance.name) selected = next.getOrNull(index.coerceAtMost(next.lastIndex))
        persist()
    }

    private fun indexOf(instance: Instance): Int =
        instances.indexOfFirst { it.name == instance.name }

    private fun load() {
        val raw = prefs?.getString("InstancesJson", null) ?: return
        runCatching {
            val array = JSONArray(raw)
            val list = ArrayList<Instance>(array.length())
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                list.add(
                    Instance(
                            name = item.optString("name"),
                            version = item.optString("version"),
                            loader = item.optString("loader"),
                            icon = item.optInt("icon"),
                            lastPlayed = item.optString("lastPlayed"),
                            favorite = item.optBoolean("favorite", false),
                            subtitle = item.optString("subtitle"),
                            gameDir = item.optString("gameDir"),
                            collection = item.optString("collection"),
                            colorTag = item.optInt("colorTag"),
                            installedAt = item.optLong("installedAt", 0L),
                            customIcon = item.optString("customIcon")
                        )
                )
            }
            if (list.isNotEmpty()) {
                val cleaned = list.filter { it.gameDir.isNotBlank() }
                instances = cleaned
                if (cleaned.isNotEmpty()) {
                    val index = (prefs?.getInt("SelectedInstance", 0) ?: 0).coerceIn(0, cleaned.lastIndex)
                    selected = cleaned[index]
                } else {
                    selected = null
                    prefs?.edit()?.remove("InstancesJson")?.apply()
                }
            }
        }
    }

    private fun persist() {
        val store = prefs ?: return
        val array = JSONArray()
        instances.forEach { instance ->
            array.put(
                JSONObject()
                    .put("name", instance.name)
                    .put("version", instance.version)
                    .put("loader", instance.loader)
                    .put("icon", instance.icon)
                    .put("lastPlayed", instance.lastPlayed)
                    .put("favorite", instance.favorite)
                    .put("subtitle", instance.subtitle)
                    .put("gameDir", instance.gameDir)
                    .put("collection", instance.collection)
                    .put("colorTag", instance.colorTag)
                    .put("installedAt", instance.installedAt)
                    .put("customIcon", instance.customIcon)
            )
        }
        val chosen = selected
        val index = if (chosen == null) 0 else {
            instances.indexOfFirst { it.name == chosen.name }.coerceAtLeast(0)
        }
        store.edit()
            .putString("InstancesJson", array.toString())
            .putInt("SelectedInstance", index)
            .apply()
    }
}
