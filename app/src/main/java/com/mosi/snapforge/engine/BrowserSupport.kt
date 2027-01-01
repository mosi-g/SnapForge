package com.mosi.snapforge.engine

import java.net.URI
import java.net.URLEncoder
import java.util.Locale

/**
 * Pure helpers for the in-app browser and cookie hand-off to yt-dlp.
 * Kept free of Android imports so they can be unit tested on the JVM.
 */
data class CookieSnapshot(
    val url: String,
    val cookieHeader: String?,
)

object BrowserSupport {
    /**
     * Neutral in-app start page (rendered locally by BrowserScreen).
     * v5: the browser no longer opens on YouTube; the app itself opens
     * on the home/search tab and the browser opens here.
     */
    const val START_URL = "snapforge://start"

    /** Kept name for callers; now the neutral start page, not YouTube. */
    const val HOME_URL = START_URL

    const val YOUTUBE_URL = "https://m.youtube.com/"

    private const val COOKIE_LIFETIME_SECONDS = 60L * 60L * 24L * 180L
    private val YOUTUBE_LOGIN_COOKIES = setOf(
        "SAPISID",
        "__Secure-3PSID",
        "__Secure-1PSID",
        "SID",
        "HSID",
        "SSID",
    )

    /**
     * Turns address-bar input into a URL. Full http(s) URLs are kept as-is,
     * host-like input gets https://, and anything else becomes a web
     * search. Blank input opens the neutral start page.
     */
    fun normalizeBrowserInput(input: String): String {
        val raw = input.trim()
        if (raw.isEmpty()) return HOME_URL
        if (raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        ) {
            return raw
        }
        val looksLikeHost = !raw.contains(' ') &&
            (raw.contains('.') || raw.startsWith("localhost", ignoreCase = true) ||
                raw.startsWith("127.0.0.1"))
        if (looksLikeHost) return "https://$raw"
        val query = URLEncoder.encode(raw, "UTF-8").replace("+", "%20")
        return "https://www.google.com/search?q=$query"
    }

    /**
     * Netscape cookie-file domain for a host, plus whether subdomains should
     * be included. Shared auth domains collapse to their registrable root so
     * cookies captured on m.youtube.com are also sent to www.youtube.com.
     */
    fun cookieDomain(host: String): Pair<String, Boolean> {
        val clean = host.trim().lowercase(Locale.US).trimEnd('.')
        if (clean.isEmpty()) return "" to false
        if (clean == "localhost" || clean.all { it.isDigit() || it == '.' } ||
            clean.contains(':')
        ) {
            return clean to false
        }
        val noWww = clean.removePrefix("www.")
        val root = when {
            noWww == "youtube.com" || noWww.endsWith(".youtube.com") ||
                noWww == "youtu.be" -> "youtube.com"
            noWww == "google.com" || noWww.endsWith(".google.com") -> "google.com"
            noWww == "soundcloud.com" || noWww.endsWith(".soundcloud.com") -> "soundcloud.com"
            noWww == "dailymotion.com" || noWww.endsWith(".dailymotion.com") -> "dailymotion.com"
            else -> noWww
        }
        return ".$root" to true
    }

    /** Parses a CookieManager header (`a=1; b=2`) into name/value pairs. */
    fun parseCookieHeader(header: String?): List<Pair<String, String>> {
        if (header.isNullOrBlank()) return emptyList()
        val result = ArrayList<Pair<String, String>>()
        header.split(';').forEach { part ->
            val piece = part.trim()
            if (piece.isEmpty()) return@forEach
            val eq = piece.indexOf('=')
            if (eq <= 0) return@forEach
            val name = piece.substring(0, eq).trim()
            val value = piece.substring(eq + 1).trim()
            if (name.isEmpty()) return@forEach
            result += name to value
        }
        return result
    }

    fun hasYouTubeLoginCookie(header: String?): Boolean =
        parseCookieHeader(header).any { (name, value) ->
            name in YOUTUBE_LOGIN_COOKIES && value.isNotBlank()
        }

    /**
     * Builds a Netscape cookie file accepted by yt-dlp's `--cookies`.
     * Returns an empty string when there are no cookies to export.
     */
    fun buildNetscapeCookieFile(
        snapshots: List<CookieSnapshot>,
        nowSeconds: Long,
    ): String {
        val seen = HashSet<String>()
        val lines = ArrayList<String>()
        val expires = nowSeconds + COOKIE_LIFETIME_SECONDS
        snapshots.forEach { snapshot ->
            val host = runCatching { URI(snapshot.url).host }.getOrNull()
                ?.takeIf { it.isNotBlank() } ?: return@forEach
            val (domain, includeSubdomains) = cookieDomain(host)
            if (domain.isEmpty()) return@forEach
            parseCookieHeader(snapshot.cookieHeader).forEach { (name, rawValue) ->
                val dedupeKey = "$domain\t$name"
                if (!seen.add(dedupeKey)) return@forEach
                val safeName = sanitizeField(name)
                val safeValue = sanitizeField(rawValue)
                if (safeName.isEmpty() || safeValue.isEmpty()) return@forEach
                lines += listOf(
                    domain,
                    if (includeSubdomains) "TRUE" else "FALSE",
                    "/",
                    "TRUE",
                    expires.toString(),
                    safeName,
                    safeValue,
                ).joinToString("\t")
            }
        }
        if (lines.isEmpty()) return ""
        return buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Generated locally by SnapForge for yt-dlp. Do not share.")
            lines.forEach { appendLine(it) }
        }
    }


    /** One cookie parsed from an imported Netscape cookies.txt file. */
    data class ImportedCookie(
        val domain: String,
        val path: String,
        val secure: Boolean,
        val name: String,
        val value: String,
    )

    /**
     * Parses a Netscape cookies.txt (as exported from a desktop browser)
     * so the user can import a session when Google blocks WebView login.
     * Malformed lines are skipped; `#HttpOnly_` lines are accepted.
     */
    fun parseNetscapeCookieFile(text: String): List<ImportedCookie> {
        val result = ArrayList<ImportedCookie>()
        text.lineSequence().forEach { rawLine ->
            var line = rawLine.trim()
            if (line.isEmpty()) return@forEach
            if (line.startsWith("#HttpOnly_")) {
                line = line.removePrefix("#HttpOnly_")
            } else if (line.startsWith("#")) {
                return@forEach
            }
            val parts = line.split('\t')
            if (parts.size < 7) return@forEach
            val domain = parts[0].trim().removePrefix(".")
            val path = parts[2].trim().ifEmpty { "/" }
            val secure = parts[3].trim().equals("TRUE", ignoreCase = true)
            val name = parts[5].trim()
            val value = parts.subList(6, parts.size).joinToString("\t").trim()
            if (domain.isEmpty() || name.isEmpty() || value.isEmpty()) return@forEach
            if (!domain.contains('.') && domain != "localhost") return@forEach
            result += ImportedCookie(domain, path, secure, name, value)
        }
        return result
    }

    private val DOWNLOAD_EXTENSIONS = setOf(
        "mp4", "mkv", "webm", "mov", "avi", "mp3", "m4a", "opus", "ogg",
        "wav", "flac", "zip", "rar", "7z", "pdf", "apk", "srt", "jpg",
        "jpeg", "png", "gif", "webp",
    )

    /** True when a URL path ends in a known downloadable file extension. */
    fun looksLikeDownloadUrl(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val path = runCatching { URI(url).path }.getOrNull() ?: return false
        val ext = path.substringAfterLast('.', "").lowercase(Locale.US)
        return ext in DOWNLOAD_EXTENSIONS
    }

    /** File name from a Content-Disposition header, or null. */
    fun fileNameFromContentDisposition(header: String?): String? {
        if (header.isNullOrBlank()) return null
        val star = Regex("filename\\*=UTF-8''([^;]+)", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)
        val plain = Regex("filename=\"?([^\";]+)\"?", RegexOption.IGNORE_CASE)
            .find(header)?.groupValues?.getOrNull(1)
        val name = (star ?: plain)?.trim()?.substringAfterLast('/')?.substringAfterLast('\\')
        return name?.takeIf { it.isNotBlank() }
    }

    private fun sanitizeField(value: String): String =
        value.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ').trim()
}
