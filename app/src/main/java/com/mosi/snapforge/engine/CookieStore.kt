package com.mosi.snapforge.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Bridges the in-app WebView cookie jar to a private Netscape cookie file
 * that yt-dlp can consume with `--cookies`. Cookie values are never logged.
 */
object CookieStore {
    private const val FILE_NAME = "browser_cookies.txt"
    private val lock = Any()

    @Volatile
    private var epoch = 0L

    private val BASE_URLS = listOf(
        "https://www.youtube.com/",
        "https://m.youtube.com/",
        "https://music.youtube.com/",
        "https://accounts.google.com/",
        "https://www.google.com/",
        "https://soundcloud.com/",
        "https://www.dailymotion.com/",
    )

    /**
     * Writes the current WebView cookies (including any visited/extra URLs)
     * to a private file and returns it, or null when there is nothing to
     * export or the export failed.
     */
    fun export(context: Context, extraUrls: List<String> = emptyList()): File? = synchronized(lock) {
        runCatching {
            val startEpoch = epoch
            val app = context.applicationContext
            val urls = LinkedHashSet<String>()
            urls += BASE_URLS
            extraUrls.forEach { raw ->
                val cleaned = raw.trim()
                if (cleaned.isEmpty()) return@forEach
                val withScheme = if (cleaned.startsWith("http://", ignoreCase = true) ||
                    cleaned.startsWith("https://", ignoreCase = true)
                ) {
                    cleaned
                } else {
                    "https://$cleaned"
                }
                val uri = runCatching { Uri.parse(withScheme) }.getOrNull() ?: return@forEach
                val host = uri.host?.takeIf { it.isNotBlank() } ?: return@forEach
                val scheme = uri.scheme?.lowercase()?.takeIf { it == "http" || it == "https" } ?: "https"
                val port = if (uri.port > 0) ":${uri.port}" else ""
                urls += "$scheme://$host$port/"
            }

            val cm = CookieManager.getInstance()
            val snapshots = onMain {
                cm.flush()
                urls.map { url -> CookieSnapshot(url, cm.getCookie(url)) }
            }
            if (startEpoch != epoch) return@runCatching null
            val content = BrowserSupport.buildNetscapeCookieFile(
                snapshots = snapshots,
                nowSeconds = System.currentTimeMillis() / 1000L,
            )
            val file = File(app.filesDir, FILE_NAME)
            val temp = File(app.filesDir, "$FILE_NAME.tmp")
            if (content.isBlank()) {
                file.delete()
                temp.delete()
                null
            } else {
                temp.writeText(content)
                if (!temp.renameTo(file)) {
                    file.writeText(content)
                    temp.delete()
                }
                // A logout may have happened while the file was being written.
                if (startEpoch != epoch) {
                    file.delete()
                    null
                } else {
                    file
                }
            }
        }.getOrNull()
    }

    /**
     * Imports a Netscape cookies.txt exported from a desktop browser into
     * the WebView cookie jar. This is the workaround when Google blocks
     * sign-in inside WebView: log in on desktop, export cookies, import
     * here; yt-dlp then receives them through [export] as usual.
     * Returns how many cookies were set (0 = nothing usable in the file).
     * Cookie values are never logged.
     */
    fun importNetscape(text: String): Int {
        val cookies = BrowserSupport.parseNetscapeCookieFile(text)
        if (cookies.isEmpty()) return 0
        return runCatching {
            onMain {
                val cm = CookieManager.getInstance()
                cm.setAcceptCookie(true)
                var count = 0
                cookies.forEach { cookie ->
                    val url = "https://${cookie.domain}${cookie.path}"
                    val value = buildString {
                        append(cookie.name).append('=').append(cookie.value)
                        append("; Domain=").append(cookie.domain)
                        append("; Path=").append(cookie.path)
                        if (cookie.secure) append("; Secure")
                    }
                    cm.setCookie(url, value)
                    count += 1
                }
                cm.flush()
                count
            }
        }.getOrDefault(0)
    }

    fun hasYouTubeLogin(context: Context): Boolean = runCatching {
        onMain {
            BrowserSupport.hasYouTubeLoginCookie(
                CookieManager.getInstance().getCookie("https://www.youtube.com/")
            )
        }
    }.getOrDefault(false)

    fun flush() {
        runCatching {
            onMain { CookieManager.getInstance().flush() }
        }
    }

    fun clear(context: Context) {
        // Never block the main thread on [lock]: a background export may be
        // waiting for the main looper to snapshot cookies. Bumping [epoch]
        // makes any in-flight export discard its stale snapshot instead.
        epoch += 1
        val app = context.applicationContext
        runCatching {
            onMain {
                val cm = CookieManager.getInstance()
                cm.removeAllCookies {
                    runCatching { cm.flush() }
                }
            }
        }
        File(app.filesDir, FILE_NAME).delete()
        File(app.filesDir, "$FILE_NAME.tmp").delete()
    }

    private fun <T> onMain(block: () -> T): T {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val latch = CountDownLatch(1)
        val holder = arrayOfNulls<Any?>(1)
        val failure = arrayOfNulls<Throwable>(1)
        Handler(Looper.getMainLooper()).post {
            try {
                holder[0] = block()
            } catch (t: Throwable) {
                failure[0] = t
            } finally {
                latch.countDown()
            }
        }
        if (!latch.await(3, TimeUnit.SECONDS)) {
            throw IllegalStateException("cookie bridge timed out")
        }
        failure[0]?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return holder[0] as T
    }
}
