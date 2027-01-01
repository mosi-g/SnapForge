package com.mosi.snapforge.engine

import android.content.Context
import android.os.Environment
import com.mosi.snapforge.R
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import java.util.concurrent.atomic.AtomicBoolean
import java.io.File

/**
 * Thin wrapper around youtubedl-android (yt-dlp + FFmpeg) that keeps
 * initialization idempotent and hides the native-library setup.
 */
object DownloadEngine {
    @Volatile
    private var initialized = false
    private val lock = Any()
    private const val ENGINE_PREFS = "snapforge_engine"
    private const val YTDLP_PREFS = "youtubedl-android"
    private const val KEY_BUNDLED_YTDLP = "bundled_ytdlp_version"

    private val prewarmStarted = AtomicBoolean(false)

    /**
     * v10: fire-and-forget warm-up from Application.onCreate, in
     * parallel with the first screen. Unpacks Python/yt-dlp/FFmpeg,
     * then spawns one persistent engine worker (see
     * [PersistentEngine]) so yt-dlp is already imported when the
     * first link check arrives. Never blocks the UI, never surfaces
     * errors; if the warm worker cannot start, jobs transparently
     * use the cold process path as before.
     */
    fun prewarm(context: Context) {
        if (!prewarmStarted.compareAndSet(false, true)) return
        PersistentEngine.warm(context)
    }

    /** Unpacks the bundled Python/yt-dlp/FFmpeg payloads once per process. */
    fun ensureReady(context: Context) {
        if (initialized) return
        synchronized(lock) {
            if (initialized) return
            val app = context.applicationContext
            installBundledYtDlp(app)
            YoutubeDL.getInstance().init(app)
            FFmpeg.getInstance().init(app)
            initialized = true
        }
    }

    /**
     * Installs the pinned yt-dlp release from res/raw/ytdlp. This refreshes
     * existing installs whose extracted binary predates the bundled release,
     * while preserving a newer version the user fetched from Settings.
     */
    private fun installBundledYtDlp(app: Context) {
        val bundled = EngineSupport.BUNDLED_YTDLP_VERSION
        val enginePrefs = app.getSharedPreferences(ENGINE_PREFS, Context.MODE_PRIVATE)
        val ytdlpPrefs = app.getSharedPreferences(YTDLP_PREFS, Context.MODE_PRIVATE)
        val dir = File(File(app.noBackupFilesDir, "youtubedl-android"), "yt-dlp")
        val binary = File(dir, "yt-dlp")

        if (enginePrefs.getString(KEY_BUNDLED_YTDLP, null) == bundled &&
            binary.isFile && binary.length() > 0L
        ) return

        val installedTag = ytdlpPrefs.getString("dlpVersion", null)
        if (EngineSupport.isNewerVersion(installedTag, bundled) && binary.isFile) {
            enginePrefs.edit().putString(KEY_BUNDLED_YTDLP, bundled).apply()
            return
        }

        if (!dir.exists() && !dir.mkdirs()) {
            throw IllegalStateException("could not create yt-dlp directory")
        }
        val temp = File(dir, "yt-dlp.bundled.tmp")
        app.resources.openRawResource(R.raw.ytdlp).use { input ->
            temp.outputStream().use { output -> input.copyTo(output) }
        }
        if (binary.exists()) binary.delete()
        if (!temp.renameTo(binary)) {
            temp.copyTo(binary, overwrite = true)
            temp.delete()
        }
        ytdlpPrefs.edit()
            .putString("dlpVersion", bundled)
            .putString("dlpVersionName", bundled)
            .apply()
        enginePrefs.edit().putString(KEY_BUNDLED_YTDLP, bundled).apply()
    }

    fun versionName(context: Context): String =
        runCatching { YoutubeDL.getInstance().versionName(context.applicationContext) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "همراه برنامه"

    fun update(context: Context): YoutubeDL.UpdateStatus? {
        ensureReady(context)
        // Warm workers hold the old yt-dlp imported in memory; kill
        // them so the next job respawns on the updated zipapp.
        PersistentEngine.shutdown()
        return YoutubeDL.getInstance()
            .updateYoutubeDL(context.applicationContext, YoutubeDL.UpdateChannel.STABLE)
    }

    /** Public Downloads/SnapForge — directly writable per youtubedl docs. */
    fun downloadDir(): File = File(
        Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
        "SnapForge",
    )
}
