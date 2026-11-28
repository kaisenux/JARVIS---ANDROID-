package com.kaisen.jarvis

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class LearningEntry(
    val id: String,
    val title: String,
    val detail: String,
    val createdAt: Long
)

/**
 * User-curated, opt-in local knowledge. This is not model training and it
 * never silently captures conversations.
 */
class LearningStore(context: Context) {
    private val prefs = context.getSharedPreferences("jarvis_learning", Context.MODE_PRIVATE)

    fun isEnabled(): Boolean = prefs.getBoolean("enabled", false)

    fun setEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("enabled", enabled).apply()
        if (!enabled) clear()
    }

    fun load(): List<LearningEntry> = runCatching {
        val array = JSONArray(prefs.getString("entries", "[]") ?: "[]")
        (0 until array.length()).map { index ->
            val item = array.getJSONObject(index)
            LearningEntry(
                item.getString("id"),
                item.getString("title"),
                item.getString("detail"),
                item.getLong("createdAt")
            )
        }
    }.getOrDefault(emptyList())

    fun add(title: String, detail: String): Boolean {
        if (!isEnabled() || title.isBlank() || detail.isBlank()) return false
        val next = listOf(LearningEntry(UUID.randomUUID().toString(), title.trim(), detail.trim(), System.currentTimeMillis())) + load()
        persist(next)
        return true
    }

    fun delete(id: String) {
        persist(load().filterNot { it.id == id })
    }

    fun clear() {
        prefs.edit().remove("entries").apply()
    }

    private fun persist(entries: List<LearningEntry>) {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("title", entry.title)
                    .put("detail", entry.detail)
                    .put("createdAt", entry.createdAt)
            )
        }
        prefs.edit().putString("entries", array.toString()).apply()
    }
}
