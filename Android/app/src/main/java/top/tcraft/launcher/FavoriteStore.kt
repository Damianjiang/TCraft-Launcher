package top.tcraft.launcher

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

data class FavoriteItem(
    val id: String,
    val slug: String,
    val title: String,
    val description: String,
    val author: String,
    val downloads: Long,
    val iconUrl: String,
    val category: String,
    val source: String = "modrinth",
    val classId: Int = 0
) {
    fun toProject(): ModrinthProject = ModrinthProject(
        id = id,
        slug = slug,
        title = title,
        description = description,
        author = author,
        downloads = downloads,
        iconUrl = iconUrl,
        categories = emptyList(),
        source = source,
        classId = classId
    )
}

object FavoriteStore {
    private const val KEY = "FavoriteResources"
    private lateinit var sp: SharedPreferences

    var items by mutableStateOf<List<FavoriteItem>>(emptyList())
        private set

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.getSharedPreferences("tcraft_launcher", Context.MODE_PRIVATE)
        items = runCatching {
            val array = JSONArray(sp.getString(KEY, "[]") ?: "[]")
            ArrayList<FavoriteItem>(array.length()).apply {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    add(
                        FavoriteItem(
                            id = item.optString("id"),
                            slug = item.optString("slug"),
                            title = item.optString("title"),
                            description = item.optString("description"),
                            author = item.optString("author"),
                            downloads = item.optLong("downloads"),
                            iconUrl = item.optString("iconUrl"),
                            category = item.optString("category", "Mod"),
                            source = item.optString("source", "modrinth"),
                            classId = item.optInt("classId", 0)
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun isFavorite(id: String): Boolean = items.any { it.id == id }

    fun toggle(project: ModrinthProject, category: String): Boolean {
        val existing = items.firstOrNull { it.id == project.id }
        val adding = existing == null
        items = if (adding) {
            items + FavoriteItem(
                id = project.id,
                slug = project.slug,
                title = project.title,
                description = project.description,
                author = project.author,
                downloads = project.downloads,
                iconUrl = project.iconUrl,
                category = category,
                source = project.source,
                classId = project.classId
            )
        } else {
            items.filterNot { it.id == project.id }
        }
        persist()
        return adding
    }

    fun addAll(entries: List<FavoriteItem>) {
        val existing = items.map { it.id }.toSet()
        val fresh = entries.filterNot { it.id in existing }
        if (fresh.isEmpty()) return
        items = items + fresh
        persist()
    }

    fun removeAll(ids: List<String>) {
        val set = ids.toSet()
        val next = items.filterNot { it.id in set }
        if (next.size == items.size) return
        items = next
        persist()
    }

    private fun persist() {
        if (!::sp.isInitialized) return
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("slug", item.slug)
                    put("title", item.title)
                    put("description", item.description)
                    put("author", item.author)
                    put("downloads", item.downloads)
                    put("iconUrl", item.iconUrl)
                    put("category", item.category)
                    put("source", item.source)
                    put("classId", item.classId)
                }
            )
        }
        sp.edit().putString(KEY, array.toString()).apply()
    }
}
