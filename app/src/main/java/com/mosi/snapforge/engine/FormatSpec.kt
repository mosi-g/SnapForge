package com.mosi.snapforge.engine

/** User-facing download presets shown on the Download tab. */
enum class DownloadFormat(val key: String) {
    VIDEO_1080("video_1080"),
    VIDEO_720("video_720"),
    VIDEO_480("video_480"),
    AUDIO_MP3("audio_mp3"),
    AUDIO_M4A("audio_m4a"),
    AUDIO_OPUS("audio_opus"),
    BEST("best"),
    SMALLEST("smallest"),
    SUBTITLES("subtitles");

    companion object {
        fun fromKey(key: String?): DownloadFormat =
            entries.firstOrNull { it.key == key } ?: VIDEO_720
    }
}

/** A single yt-dlp command-line option (flag or flag + argument). */
data class FormatOption(val name: String, val value: String? = null)

/**
 * Pure mapping from a [DownloadFormat] to the yt-dlp options used for
 * it. Kept free of Android types so it can be unit tested on the JVM.
 */
object FormatSpec {

    fun options(
        format: DownloadFormat,
        outputTemplate: String,
        playlist: Boolean,
    ): List<FormatOption> {
        val opts = mutableListOf<FormatOption>()
        opts += FormatOption("-o", outputTemplate)
        opts += FormatOption("--newline")
        opts += FormatOption("--no-mtime")
        if (!playlist) opts += FormatOption("--no-playlist")

        when (format) {
            DownloadFormat.VIDEO_1080 -> addVideo(opts, 1080)
            DownloadFormat.VIDEO_720 -> addVideo(opts, 720)
            DownloadFormat.VIDEO_480 -> addVideo(opts, 480)
            DownloadFormat.AUDIO_MP3 -> addAudio(opts, "mp3")
            DownloadFormat.AUDIO_M4A -> addAudio(opts, "m4a")
            DownloadFormat.AUDIO_OPUS -> addAudio(opts, "opus")
            DownloadFormat.BEST -> {
                opts += FormatOption(
                    "-f",
                    "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best",
                )
                opts += FormatOption("--merge-output-format", "mp4")
            }
            DownloadFormat.SMALLEST -> {
                opts += FormatOption("-S", "+size")
                opts += FormatOption("--merge-output-format", "mp4")
            }
            DownloadFormat.SUBTITLES -> {
                opts += FormatOption("--skip-download")
                opts += FormatOption("--write-subs")
                opts += FormatOption("--write-auto-subs")
                opts += FormatOption("--sub-langs", "en.*,fa.*")
                opts += FormatOption("--convert-subs", "srt")
            }
        }
        return opts
    }

    private fun addVideo(opts: MutableList<FormatOption>, height: Int) {
        opts += FormatOption(
            "-f",
            "bestvideo[height<=$height][ext=mp4]+bestaudio[ext=m4a]/" +
                "bestvideo[height<=$height]+bestaudio/best[height<=$height]/best",
        )
        opts += FormatOption("--merge-output-format", "mp4")
    }

    private fun addAudio(opts: MutableList<FormatOption>, codec: String) {
        opts += FormatOption("-f", "bestaudio/best")
        opts += FormatOption("-x")
        opts += FormatOption("--audio-format", codec)
        opts += FormatOption("--audio-quality", "0")
    }
}
