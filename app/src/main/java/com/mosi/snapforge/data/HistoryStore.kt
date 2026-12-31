package com.mosi.snapforge.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class HistoryItem(
    val id: String,
    val title: String,
    val url: String,
    val formatLabel: String,
    val thumbnail: String? = null,
    val path: String? = null,
    val timestamp: Long,
)

/** Local-only download history stored as JSON in SharedPreferences. */
class HistoryStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("snapforge_history", Context.MODE_PRIVATE)

    fun load(): List<HistoryItem> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        HistoryItem(
                            id = id,
                            title = o.optString("title"),
                            url = o.optString("url"),
                            formatLabel = o.optString("formatLabel").ifBlank {
                                o.optString("formatKey")
                            },
                            thumbnail = if (o.isNull("thumbnail")) null
                            else o.optString("thumbnail").takeIf { it.isNotBlank() },
                            path = if (o.isNull("path")) null
                            else o.optString("path").takeIf { it.isNotBlank() },
                            timestamp = o.optLong("timestamp"),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun add(item: HistoryItem): List<HistoryItem> {
        val next = (listOf(item) + load().filterNot { it.id == item.id }).take(MAX_ITEMS)
        save(next)
        return next
    }

    fun remove(id: String): List<HistoryItem> {
        val next = load().filterNot { it.id == id }
        save(next)
        return next
    }

    fun clear(): List<HistoryItem> {
        save(emptyList())
        return emptyList()
    }

    private fun save(items: List<HistoryItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("title", item.title)
                    put("url", item.url)
                    put("formatLabel", item.formatLabel)
                    put("thumbnail", item.thumbnail ?: JSONObject.NULL)
                    put("path", item.path ?: JSONObject.NULL)
                    put("timestamp", item.timestamp)
                }
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object {
        const val KEY = "items"
        const val MAX_ITEMS = 200
    }
}
