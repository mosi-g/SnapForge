package com.mosi.snapforge.engine

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import java.io.File
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Bridges the in-app WebView cookie jar to a private Netscape cookie file
 * that yt-dlp can consume with `--cookies`. Cookie values are never logged.
 */
object CookieStore {
    // Legacy single shared file (pre-v8). New exports are per-job files
    // (browser_cookies-<uuid>.txt) so each job can delete its own cookie
    // file in a finally block without racing a parallel probe/download
    // that is still reading its copy.
    private const val FILE_NAME = "browser_cookies.txt"
    private const val JOB_FILE_PREFIX = "browser_cookies-"
    private const val STALE_JOB_FILE_MS = 24L * 60L * 60L * 1000L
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
     * to a private per-job file and returns it, or null when there is
     * nothing to export or the export failed. The caller owns the file and
     * MUST pass it to [deleteExported] in a finally block after the job
     * (probe/search/download) finishes, so session cookies do not sit on
     * disk between jobs.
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
            sweepStaleJobFiles(app)
            // A legacy shared file from an older version must not linger.
            shred(File(app.filesDir, FILE_NAME))
            if (content.isBlank()) {
                null
            } else {
                val file = File(app.filesDir, "$JOB_FILE_PREFIX${UUID.randomUUID()}.txt")
                val temp = File(app.filesDir, file.name + ".tmp")
                temp.writeText(content)
                if (!temp.renameTo(file)) {
                    file.writeText(content)
                    temp.delete()
                }
                // A logout may have happened while the file was being written.
                if (startEpoch != epoch) {
                    shred(file)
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
        deleteAllExported(app)
    }

    /**
     * Deletes one per-job cookie file exported by [export]. Call in a
     * finally block after every probe/search/download job. Only files this
     * object created inside the private files dir are touched; anything
     * else is ignored, so a stray path can never delete user files.
     */
    fun deleteExported(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val app = context.applicationContext
            val file = File(path)
            val parent = file.canonicalFile.parentFile
            if (parent == null || parent != app.filesDir.canonicalFile) return
            if (!isExportedName(file.name)) return
            shred(file)
            shred(File(app.filesDir, file.name + ".tmp"))
        }
    }

    private fun isExportedName(name: String): Boolean =
        name == FILE_NAME || name == "$FILE_NAME.tmp" ||
            (name.startsWith(JOB_FILE_PREFIX) &&
                (name.endsWith(".txt") || name.endsWith(".txt.tmp")))

    private fun deleteAllExported(app: Context) {
        runCatching {
            app.filesDir.listFiles()?.forEach { file ->
                if (file.isFile && isExportedName(file.name)) shred(file)
            }
        }
    }

    /** Removes job files orphaned by a process kill; never touches fresh ones. */
    private fun sweepStaleJobFiles(app: Context) {
        runCatching {
            val cutoff = System.currentTimeMillis() - STALE_JOB_FILE_MS
            app.filesDir.listFiles()?.forEach { file ->
                if (file.isFile && file.name.startsWith(JOB_FILE_PREFIX) &&
                    file.lastModified() < cutoff
                ) {
                    shred(file)
                }
            }
        }
    }

    /** Best-effort overwrite before delete: cookie files are credentials. */
    private fun shred(file: File) {
        runCatching {
            if (file.isFile) {
                val length = file.length()
                if (length in 1..(4L * 1024L * 1024L)) {
                    file.outputStream().use { out ->
                        val zeros = ByteArray(4096)
                        var remaining = length
                        while (remaining > 0) {
                            val chunk = minOf(remaining, zeros.size.toLong()).toInt()
                            out.write(zeros, 0, chunk)
                            remaining -= chunk
                        }
                    }
                }
            }
            file.delete()
        }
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
