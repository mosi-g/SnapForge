package com.mosi.snapforge.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class HistoryItem(
    val id: String,
    val title: String,
    val url: String,
    val formatLabel: String,
    val thumbnail: String? = null,
    val path: String? = null,
    val timestamp: Long,
    val sizeBytes: Long = 0,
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
                            sizeBytes = o.optLong("sizeBytes", 0L).let { stored ->
                                if (stored > 0L) stored else {
                                    val filePath = if (o.isNull("path")) null else o.optString("path")
                                    filePath?.let { path -> File(path).takeIf { it.exists() }?.length() } ?: 0L
                                }
                            },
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

    fun removeMany(ids: Set<String>): List<HistoryItem> {
        if (ids.isEmpty()) return load()
        val next = load().filterNot { it.id in ids }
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
                    put("sizeBytes", item.sizeBytes)
                }
            )
        }
        // commit(): history is written by the download service, possibly
        // moments before the process is killed; the entry must not vanish.
        prefs.edit().putString(KEY, arr.toString()).commit()
    }

    private companion object {
        const val KEY = "items"
        const val MAX_ITEMS = 200
    }
}
