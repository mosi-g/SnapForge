package com.mosi.snapforge.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Subscription(
    val id: String,
    val url: String,
    val title: String,
    val thumbnail: String? = null,
    val addedAt: Long = System.currentTimeMillis(),
)

/** Local channel subscriptions (no account, no sync). */
class SubscriptionStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("snapforge_subscriptions", Context.MODE_PRIVATE)

    fun load(): List<Subscription> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val url = o.optString("url")
                    if (id.isBlank() || url.isBlank()) continue
                    add(
                        Subscription(
                            id = id,
                            url = url,
                            title = o.optString("title").ifBlank { url },
                            thumbnail = if (o.isNull("thumbnail")) null
                            else o.optString("thumbnail").takeIf { it.isNotBlank() },
                            addedAt = o.optLong("addedAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun add(item: Subscription): List<Subscription> {
        val next = (listOf(item) + load().filterNot { it.url == item.url || it.id == item.id })
            .take(MAX_ITEMS)
        save(next)
        return next
    }

    fun remove(id: String): List<Subscription> {
        val next = load().filterNot { it.id == id }
        save(next)
        return next
    }

    fun update(id: String, title: String, thumbnail: String?): List<Subscription> {
        val next = load().map { item ->
            if (item.id == id) {
                item.copy(
                    title = title.ifBlank { item.title },
                    thumbnail = thumbnail?.takeIf { it.isNotBlank() } ?: item.thumbnail,
                )
            } else {
                item
            }
        }
        save(next)
        return next
    }

    private fun save(items: List<Subscription>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("url", item.url)
                    put("title", item.title)
                    put("thumbnail", item.thumbnail ?: JSONObject.NULL)
                    put("addedAt", item.addedAt)
                }
            )
        }
        prefs.edit().putString(KEY, arr.toString()).apply()
    }

    private companion object {
        const val KEY = "subscriptions"
        const val MAX_ITEMS = 100
    }
}
