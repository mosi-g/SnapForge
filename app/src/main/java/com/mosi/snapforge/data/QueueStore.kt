package com.mosi.snapforge.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

enum class QueueStatus(val key: String) {
    QUEUED("queued"),
    DOWNLOADING("downloading"),
    FAILED("failed"),
    CANCELED("canceled");

    companion object {
        fun fromKey(key: String?): QueueStatus =
            entries.firstOrNull { it.key == key } ?: QUEUED
    }
}

data class QueueItem(
    val id: String,
    val url: String,
    val title: String,
    val thumbnail: String?,
    val formatLabel: String,
    val presetKey: String?,
    val selector: String?,
    val audioOnly: Boolean,
    val mergeOutputFormat: String?,
    val allowUnplayable: Boolean = false,
    val customFileName: String? = null,
    val playlist: Boolean,
    // v8: saved probe JSON for --load-info-json reuse (single video only;
    // null for playlists and for items queued before v8).
    val infoJsonPath: String? = null,
    val status: QueueStatus = QueueStatus.QUEUED,
    val progress: Float = 0f,
    val etaSeconds: Long = -1L,
    val message: String? = null,
    val outputPath: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
)

/** Local persistence for the download queue (survives app restarts). */
class QueueStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("snapforge_queue", Context.MODE_PRIVATE)

    fun load(): List<QueueItem> {
        val raw = prefs.getString(KEY, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    if (id.isBlank()) continue
                    add(
                        QueueItem(
                            id = id,
                            url = o.optString("url"),
                            title = o.optString("title"),
                            thumbnail = o.nullableString("thumbnail"),
                            formatLabel = o.optString("formatLabel"),
                            presetKey = o.nullableString("presetKey"),
                            selector = o.nullableString("selector"),
                            audioOnly = o.optBoolean("audioOnly", false),
                            mergeOutputFormat = o.nullableString("mergeOutputFormat"),
                            allowUnplayable = o.optBoolean("allowUnplayable", false),
                            customFileName = o.nullableString("customFileName"),
                            playlist = o.optBoolean("playlist", false),
                            infoJsonPath = o.nullableString("infoJsonPath"),
                            status = QueueStatus.fromKey(o.optString("status")),
                            progress = o.optDouble("progress", 0.0).toFloat(),
                            etaSeconds = o.optLong("etaSeconds", -1L),
                            message = o.nullableString("message"),
                            outputPath = o.nullableString("outputPath"),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(items: List<QueueItem>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("url", item.url)
                    put("title", item.title)
                    put("thumbnail", item.thumbnail ?: JSONObject.NULL)
                    put("formatLabel", item.formatLabel)
                    put("presetKey", item.presetKey ?: JSONObject.NULL)
                    put("selector", item.selector ?: JSONObject.NULL)
                    put("audioOnly", item.audioOnly)
                    put("mergeOutputFormat", item.mergeOutputFormat ?: JSONObject.NULL)
                    put("allowUnplayable", item.allowUnplayable)
                    put("customFileName", item.customFileName ?: JSONObject.NULL)
                    put("playlist", item.playlist)
                    put("infoJsonPath", item.infoJsonPath ?: JSONObject.NULL)
                    put("status", item.status.key)
                    put("progress", item.progress.toDouble())
                    put("etaSeconds", item.etaSeconds)
                    put("message", item.message ?: JSONObject.NULL)
                    put("outputPath", item.outputPath ?: JSONObject.NULL)
                    put("createdAt", item.createdAt)
                }
            )
        }
        // commit(), not apply(): the queue must survive the process being
        // killed right after enqueue/cancel (foreground-service downloads
        // are expected to outlive the UI, and a lost write loses the job).
        prefs.edit().putString(KEY, arr.toString()).commit()
    }

    private fun JSONObject.nullableString(name: String): String? {
        if (!has(name) || isNull(name)) return null
        return optString(name).takeIf { it.isNotBlank() }
    }

    private companion object {
        const val KEY = "items"
    }
}
