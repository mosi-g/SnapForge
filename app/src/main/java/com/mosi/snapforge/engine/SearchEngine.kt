package com.mosi.snapforge.engine

import android.content.Context
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder

/** Top site/source tabs on the home screen. */
enum class SearchTab(val key: String) {
    SEARCH("search"),
    YOUTUBE("youtube"),
    MUSIC("music"),
    MORE("more"),
    SUBS("subs"),
}

/** Search providers available inside the "More" tab. */
enum class MoreSite(val key: String) {
    SOUNDCLOUD("soundcloud"),
    DAILYMOTION("dailymotion"),
}

/** One result in a search or channel listing. */
data class SearchResult(
    val id: String,
    val url: String,
    val title: String,
    val uploader: String?,
    val durationSeconds: Int,
    val thumbnail: String?,
    val channelUrl: String?,
    val channelName: String?,
)

data class SearchPage(
    val title: String?,
    val results: List<SearchResult>,
)

/**
 * Runs yt-dlp searches/listings and parses its flat-playlist JSON.
 * [DownloadEngine.ensureReady] must be called before any method here.
 */
object SearchEngine {

    fun search(
        context: Context,
        tab: SearchTab,
        query: String,
        moreSite: MoreSite = MoreSite.SOUNDCLOUD,
        limit: Int = 12,
        cookiePath: String? = null,
    ): SearchPage {
        val clean = query.trim()
        require(clean.isNotEmpty()) { "empty query" }
        val target = when (tab) {
            SearchTab.SEARCH -> "ytsearch$limit:$clean"
            SearchTab.YOUTUBE ->
                "https://www.youtube.com/results?search_query=${encodeQuery(clean)}&sp=EgIQAQ%3D%3D"
            SearchTab.MUSIC ->
                "https://music.youtube.com/search?q=${encodeQuery(clean)}" +
                    "&sp=EgWKAQIIAWoKEAoQAxAEEAkQBQ%3D%3D#songs"
            SearchTab.MORE -> when (moreSite) {
                MoreSite.SOUNDCLOUD -> "scsearch$limit:$clean"
                MoreSite.DAILYMOTION ->
                    "https://www.dailymotion.com/search/${encodePath(clean)}/videos"
            }
            SearchTab.SUBS -> error("subscriptions do not search")
        }
        return executePlaylist(context, target, limit, cookiePath)
    }

    fun channelLatest(context: Context, url: String, limit: Int = 12, cookiePath: String? = null): SearchPage {
        val target = normalizeChannelUrl(url) ?: error("invalid channel URL")
        return executePlaylist(context, target, limit, cookiePath)
    }

    /**
     * Accepts http(s) channel/playlist URLs, @handles or plain handles.
     * Rejects direct video URLs so subscriptions stay channel-like.
     */
    fun normalizeChannelUrl(input: String): String? {
        val text = input.trim()
        if (text.isEmpty()) return null
        val raw = when {
            text.startsWith("http://") || text.startsWith("https://") -> text
            text.startsWith("@") -> "https://www.youtube.com/$text"
            text.matches(Regex("^[A-Za-z0-9._-]+$")) -> "https://www.youtube.com/@$text"
            else -> return null
        }
        val lower = raw.lowercase()
        if (lower.contains("youtube.com/watch") || lower.contains("youtu.be/")) return null
        return raw.substringBefore('#').substringBefore('?').trimEnd('/')
    }

    private fun executePlaylist(context: Context, target: String, limit: Int, cookiePath: String?): SearchPage {
        val safeLimit = limit.coerceIn(1, 30)
        val request = YoutubeDLRequest(target)
        request.addOption("--dump-single-json")
        request.addOption("--flat-playlist")
        request.addOption("--playlist-end", safeLimit)
        request.addOption("--ignore-errors")
        request.addOption("--no-warnings")
        request.addOption("--socket-timeout", "10")
        // v8: no automatic retries for network/login errors (fail fast).
        request.addOption("--retries", "0")
        request.addOption("--extractor-retries", "0")
        request.addOption("--cache-dir", File(context.cacheDir, "yt-dlp").absolutePath)
        cookiePath?.takeIf { it.isNotBlank() }?.let { request.addOption("--cookies", it) }
        // v10: warm persistent engine, cold fallback inside.
        val response = PersistentEngine.execute(context, request)
        return parseResponse(response.out, safeLimit)
    }

    internal fun parseResponse(raw: String, limit: Int): SearchPage {
        val root = JSONObject(raw.trim())
        val entries = root.optJSONArray("entries")
        val results = ArrayList<SearchResult>()
        if (entries != null) {
            for (i in 0 until entries.length()) {
                if (results.size >= limit) break
                val entry = entries.optJSONObject(i) ?: continue
                val result = parseEntry(entry) ?: continue
                results += result
            }
        } else {
            parseEntry(root)?.let { results += it }
        }
        return SearchPage(
            title = root.str("title") ?: root.str("fulltitle"),
            results = results.distinctBy { it.url }.take(limit),
        )
    }

    private fun parseEntry(entry: JSONObject): SearchResult? {
        val type = entry.str("_type")
        if (type == "playlist") return null
        val id = entry.str("id") ?: ""
        val ieKey = entry.str("ie_key") ?: ""
        var url = sequenceOf(
            entry.str("url"),
            entry.str("webpage_url"),
            entry.str("original_url"),
        ).firstOrNull { it != null && (it.startsWith("http://") || it.startsWith("https://")) }

        val isYouTube = ieKey.contains("Youtube", ignoreCase = true) ||
            entry.has("channel_id") ||
            url?.contains("youtube.com") == true ||
            url?.contains("youtu.be") == true

        if (url == null && id.isNotBlank() && isYouTube) {
            url = "https://www.youtube.com/watch?v=$id"
        }
        if (url == null) return null

        val title = entry.str("title") ?: entry.str("fulltitle") ?: entry.str("description") ?: url
        val uploader = entry.str("uploader") ?: entry.str("channel") ?: entry.str("creator")
        val channelName = entry.str("channel") ?: entry.str("uploader") ?: uploader
        val duration = durationSeconds(entry)
        val thumbnail = parseThumbnail(entry, id, isYouTube)

        val channelId = entry.str("channel_id") ?: entry.str("uploader_id")
        var channelUrl = (entry.str("channel_url") ?: entry.str("uploader_url"))
            ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        if (channelUrl == null && isYouTube && !channelId.isNullOrBlank()) {
            val clean = channelId.removePrefix("/")
            channelUrl = when {
                clean.startsWith("@") -> "https://www.youtube.com/$clean/videos"
                clean.startsWith("UC") && clean.length >= 20 ->
                    "https://www.youtube.com/channel/$clean/videos"
                clean.startsWith("http") -> clean
                else -> null
            }
        }

        return SearchResult(
            id = id.ifBlank { url },
            url = url,
            title = title.trim(),
            uploader = uploader?.trim(),
            durationSeconds = duration,
            thumbnail = thumbnail,
            channelUrl = channelUrl?.let { normalizeChannelUrl(it) },
            channelName = channelName?.trim(),
        )
    }

    private fun durationSeconds(entry: JSONObject): Int {
        if (!entry.has("duration") || entry.isNull("duration")) return 0
        return entry.optDouble("duration", 0.0)
            .takeIf { it.isFinite() && it > 0.0 }
            ?.toInt()
            ?: 0
    }

    private fun parseThumbnail(entry: JSONObject, id: String, isYouTube: Boolean): String? {
        entry.str("thumbnail")?.takeIf { it.startsWith("http") }?.let { return it }
        val thumbnails = entry.optJSONArray("thumbnails")
        if (thumbnails != null) {
            var best: String? = null
            var bestWidth = -1
            for (i in 0 until thumbnails.length()) {
                val thumb = thumbnails.optJSONObject(i) ?: continue
                val url = thumb.str("url")?.takeIf { it.startsWith("http") } ?: continue
                val width = thumb.optInt("width", 0)
                if (best == null || width >= bestWidth) {
                    best = url
                    bestWidth = width
                }
            }
            if (best != null) return best
        }
        if (isYouTube && id.isNotBlank()) return "https://i.ytimg.com/vi/$id/hqdefault.jpg"
        return null
    }

    private fun JSONObject.str(name: String): String? {
        if (!has(name) || isNull(name)) return null
        val value = optString(name).trim()
        return value.takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun encodeQuery(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun encodePath(value: String): String =
        URLEncoder.encode(value, "UTF-8").replace("+", "%20")
}
