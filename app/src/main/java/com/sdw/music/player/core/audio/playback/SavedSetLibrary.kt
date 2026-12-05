package com.sdw.music.player.core.audio.playback

import android.content.Context
import android.content.SharedPreferences
import org.json.JSONArray
import org.json.JSONObject

/**
 * 【V12.0 P3】已保存 Set 库 —— 把规划好的序列（路径列表）持久化，可随时重新加载复用。
 * 与 PlaylistManager 同款 SharedPreferences + JSON 方案，不引入新依赖。
 * 存路径而非下标：歌单重排/扫描后仍能按路径还原。
 */
data class SavedSet(
    val id: Long,                 // 创建时间戳（唯一）
    val name: String,             // 用户命名或 "Set #N"
    val paths: List<String>,
    val seedPath: String,
    val durationMin: Int,
    val createdAt: Long
)

object SavedSetLibrary {
    private const val PREFS_NAME = "sdw_saved_sets"
    private const val KEY_SETS = "sets_json"
    private var prefs: SharedPreferences? = null
    private val listeners = mutableListOf<() -> Unit>()

    fun init(context: Context) {
        if (prefs == null) prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    fun addListener(listener: () -> Unit) { listeners.add(listener) }
    fun removeListener(listener: () -> Unit) { listeners.remove(listener) }
    private fun notifyChanged() { listeners.toList().forEach { runCatching { it() } } }

    fun list(): List<SavedSet> {
        val p = prefs ?: return emptyList()
        val json = p.getString(KEY_SETS, "") ?: ""
        if (json.isBlank()) return emptyList()
        return try {
            val root = JSONArray(json)
            (0 until root.length()).map { i ->
                val o = root.getJSONObject(i)
                val arr = o.optJSONArray("paths")
                val paths = (0 until (arr?.length() ?: 0)).mapNotNull { arr?.optString(it) }
                SavedSet(
                    id = o.optLong("id", 0L),
                    name = o.optString("name", "Set"),
                    paths = paths,
                    seedPath = o.optString("seed", ""),
                    durationMin = o.optInt("min", 60),
                    createdAt = o.optLong("at", 0L)
                )
            }
        } catch (t: Throwable) {
            emptyList()
        }
    }

    fun save(set: SavedSet) {
        val p = prefs ?: return
        val all = list().filter { it.id != set.id }.toMutableList()
        all.add(set)
        persist(p, all)
        notifyChanged()
    }

    fun delete(id: Long) {
        val p = prefs ?: return
        persist(p, list().filter { it.id != id })
        notifyChanged()
    }

    private fun persist(p: SharedPreferences, sets: List<SavedSet>) {
        val root = JSONArray()
        sets.forEach { s ->
            val o = JSONObject()
            o.put("id", s.id)
            o.put("name", s.name)
            val arr = JSONArray()
            s.paths.forEach { arr.put(it) }
            o.put("paths", arr)
            o.put("seed", s.seedPath)
            o.put("min", s.durationMin)
            o.put("at", s.createdAt)
            root.put(o)
        }
        p.edit().putString(KEY_SETS, root.toString()).apply()
    }
}
