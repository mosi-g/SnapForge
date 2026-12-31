package com.mosi.snapforge.engine

import android.content.Context
import android.os.Environment
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import java.io.File

/**
 * Thin wrapper around youtubedl-android (yt-dlp + FFmpeg) that keeps
 * initialization idempotent and hides the native-library setup.
 */
object DownloadEngine {
    @Volatile
    private var initialized = false
    private val lock = Any()

    /** Unpacks the bundled Python/yt-dlp/FFmpeg payloads once per process. */
    fun ensureReady(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val app = context.applicationContext
            YoutubeDL.getInstance().init(app)
            FFmpeg.getInstance().init(app)
            initialized = true
        }
    }

    fun versionName(context: Context): String =
        runCatching { YoutubeDL.getInstance().versionName(context.applicationContext) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "همراه برنامه"

    fun update(context: Context): YoutubeDL.UpdateStatus? {
        ensureReady(context)
        return YoutubeDL.getInstance()
            .updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)
    }

    /** Public Downloads/SnapForge — directly writable per youtubedl docs. */
    fun downloadDir(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "SnapForge",
    )
}
