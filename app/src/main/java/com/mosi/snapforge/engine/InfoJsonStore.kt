package com.mosi.snapforge.engine

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * Saved yt-dlp probe JSON, reused at download time via
 * --load-info-json so tapping a format does not pay for a second full
 * extraction (the probe already resolved every format URL).
 *
 * Files live in the private files dir: an info dict contains signed
 * media URLs and may contain request headers, so it is treated like
 * the cookie export — never in shared storage, pruned aggressively,
 * deleted after a successful download.
 *
 * Freshness: signed media URLs expire (minutes on some sites, hours on
 * YouTube), so a file older than [MAX_AGE_MS] is not reused; the
 * download then probes the page URL normally. Even inside the window
 * an expired URL can slip through — yt-dlp itself falls back to the
 * webpage URL in that case, and the queue manager has a second,
 * error-class-gated fallback (see ErrorSupport.shouldFallbackFromInfoJson).
 */
object InfoJsonStore {

    /** Reuse window for a saved probe. */
    const val MAX_AGE_MS = 60L * 60L * 1000L

    /** Hard prune: nothing older than this stays on disk. */
    private const val PRUNE_AGE_MS = 24L * 60L * 60L * 1000L
    private const val MAX_FILES = 20

    private fun dir(context: Context): File =
        File(context.applicationContext.filesDir, "info-json")

    private fun fileForUrl(context: Context, url: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(url.trim().toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
        return File(dir(context), "$digest.info.json")
    }

    /**
     * Saves [json] (the raw --dump-single-json output for [url])
     * atomically and returns the file, or null when the write failed.
     * A failed save is not fatal: the download just re-probes.
     */
    fun save(context: Context, url: String, json: String): File? = runCatching {
        if (json.isBlank()) return null
        val dir = dir(context)
        if (!dir.exists() && !dir.mkdirs()) return null
        prune(dir)
        val file = fileForUrl(context, url)
        val temp = File(dir, file.name + ".tmp")
        temp.writeText(json)
        if (!temp.renameTo(file)) {
            file.writeText(json)
            temp.delete()
        }
        file
    }.getOrNull()

    /** The saved probe for [url] when it exists and is still fresh. */
    fun freshFile(context: Context, url: String): File? =
        fileForUrl(context, url).takeIf { isFresh(it) }

    fun isFresh(file: File?, nowMs: Long = System.currentTimeMillis()): Boolean =
        file != null && file.isFile && file.length() > 0L &&
            nowMs - file.lastModified() in 0..MAX_AGE_MS

    /** Deletes one saved probe; only files inside our own dir are touched. */
    fun delete(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        runCatching {
            val file = File(path)
            val parent = file.canonicalFile.parentFile ?: return
            if (parent != dir(context).canonicalFile) return
            file.delete()
            File(parent, file.name + ".tmp").delete()
        }
    }

    private fun prune(dir: File) {
        runCatching {
            val now = System.currentTimeMillis()
            val files = dir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".info.json") }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            files.forEachIndexed { index, file ->
                if (index >= MAX_FILES || now - file.lastModified() > PRUNE_AGE_MS) {
                    file.delete()
                }
            }
            // Orphaned temp files from a killed process.
            dir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".tmp") && now - it.lastModified() > PRUNE_AGE_MS }
                ?.forEach { it.delete() }
        }
    }
}
