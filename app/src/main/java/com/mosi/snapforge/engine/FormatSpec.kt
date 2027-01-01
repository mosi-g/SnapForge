package com.mosi.snapforge.engine

import com.yausername.youtubedl_android.mapper.VideoInfo
import java.util.Locale

/** User-facing download presets kept as quick fallbacks. */
enum class DownloadFormat(val key: String) {
    VIDEO_1080("video_1080"),
    VIDEO_720("video_720"),
    VIDEO_480("video_480"),
    AUDIO_MP3("audio_mp3"),
    AUDIO_M4A("audio_m4a"),
    AUDIO_OPUS("audio_opus"),
    BEST("best"),
    SMALLEST("smallest"),
    SUBTITLES("subtitles"),
    THUMBNAIL("thumbnail");

    companion object {
        fun fromKey(key: String?): DownloadFormat =
            entries.firstOrNull { it.key == key } ?: VIDEO_720
    }
}

/** A single yt-dlp command-line option (flag or flag + argument). */
data class FormatOption(val name: String, val value: String? = null)

/** What kind of stream a format from yt-dlp contains. */
enum class FormatKind {
    VIDEO_WITH_AUDIO,
    VIDEO_ONLY,
    AUDIO_ONLY,
}

/**
 * A concrete format from yt-dlp's format list that the user can pick
 * from the exact format picker.
 */
data class ExactFormat(
    val formatId: String,
    val ext: String,
    val width: Int,
    val height: Int,
    val fps: Int,
    val videoCodec: String?,
    val audioCodec: String?,
    val sizeBytes: Long,
    val bitrateKbps: Int,
    val note: String?,
    val kind: FormatKind,
    val selector: String,
    val audioOnly: Boolean,
    val mergeOutputFormat: String?,
) {
    /** Quality number users expect: short side, so 1080x1920 vertical = 1080p, not 1920p. */
    val quality: Int get() = when {
        width > 0 && height > 0 -> minOf(width, height)
        else -> maxOf(width, height)
    }
}

/** A complete download request chosen from the format sheet or a preset. */
data class DownloadSelection(
    val label: String,
    val presetKey: String? = null,
    val formatSelector: String? = null,
    val audioOnly: Boolean = false,
    val mergeOutputFormat: String? = null,
    val customFileName: String? = null,
    val mediaType: String? = null,
    val formatId: String? = null,
    val allowUnplayable: Boolean = false,
)

/**
 * Pure mapping from a user selection to the yt-dlp options used for it.
 * Kept free of Android types so it can be unit tested on the JVM.
 */
object FormatSpec {

    fun options(
        format: DownloadFormat,
        outputTemplate: String,
        playlist: Boolean,
    ): List<FormatOption> {
        val opts = baseOptions(outputTemplate, playlist)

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
            DownloadFormat.THUMBNAIL -> {
                opts += FormatOption("--skip-download")
                opts += FormatOption("--write-thumbnail")
                opts += FormatOption("--convert-thumbnails", "jpg")
            }
        }
        return opts
    }

    /**
     * Options for an exact format picked from [exactFormats] or for a
     * preset fallback stored in [DownloadSelection.presetKey].
     */
    fun optionsForSelection(
        selection: DownloadSelection,
        outputTemplate: String,
        playlist: Boolean,
    ): List<FormatOption> {
        selection.presetKey?.takeIf { it.isNotBlank() }?.let { key ->
            val presetOpts = options(DownloadFormat.fromKey(key), outputTemplate, playlist).toMutableList()
            if (selection.allowUnplayable) presetOpts += FormatOption("--allow-unplayable-formats")
            return presetOpts
        }

        val opts = baseOptions(outputTemplate, playlist)
        val selector = selection.formatSelector?.takeIf { it.isNotBlank() } ?: "best"
        opts += FormatOption("-f", selector)
        if (selection.allowUnplayable) opts += FormatOption("--allow-unplayable-formats")
        if (!selection.audioOnly) {
            selection.mergeOutputFormat?.takeIf { it.isNotBlank() }?.let { merge ->
                opts += FormatOption("--merge-output-format", merge)
            }
        }
        return opts
    }

    /**
     * Converts the raw yt-dlp format list into displayable/downloadable
     * exact rows. Video-with-audio formats come first, then video-only
     * (which get merged with the best audio), then audio-only formats.
     */
    fun exactFormats(info: VideoInfo): List<ExactFormat> =
        exactFormats(
            info.formats.orEmpty().map { format ->
                RawFormat(
                    formatId = format.formatId,
                    ext = format.ext,
                    width = format.width,
                    height = format.height,
                    fps = format.fps,
                    vcodec = format.vcodec,
                    acodec = format.acodec,
                    fileSize = format.fileSize,
                    fileSizeApproximate = format.fileSizeApproximate,
                    tbr = format.tbr,
                    abr = format.abr,
                    formatNote = format.formatNote,
                )
            }
        )

    /** Plain format data used by [exactFormats] so the mapping is unit-testable. */
    data class RawFormat(
        val formatId: String?,
        val ext: String?,
        val width: Int = 0,
        val height: Int = 0,
        val fps: Int = 0,
        val vcodec: String? = null,
        val acodec: String? = null,
        val fileSize: Long = 0,
        val fileSizeApproximate: Long = 0,
        val tbr: Int = 0,
        val abr: Int = 0,
        val formatNote: String? = null,
    )

    fun exactFormats(rawFormats: List<RawFormat>): List<ExactFormat> {
        val videoWithAudio = ArrayList<ExactFormat>()
        val videoOnly = ArrayList<ExactFormat>()
        val audioOnly = ArrayList<ExactFormat>()
        val seen = HashSet<String>()

        rawFormats.forEach { format ->
            val id = format.formatId?.trim().orEmpty()
            if (id.isEmpty() || id.startsWith("sb") || !seen.add(id)) return@forEach
            val ext = format.ext?.trim()?.lowercase(Locale.US).orEmpty().ifBlank { "bin" }
            if (ext == "mhtml") return@forEach

            val vcodec = format.vcodec?.trim()?.takeIf { it.isNotEmpty() && it != "none" }
            val acodec = format.acodec?.trim()?.takeIf { it.isNotEmpty() && it != "none" }
            val hasVideo = vcodec != null || format.height > 0 || format.width > 0
            val hasAudio = acodec != null || format.abr > 0 || format.vcodec == "none"
            if (!hasVideo && !hasAudio) return@forEach

            val size = if (format.fileSize > 0) format.fileSize else format.fileSizeApproximate
            val bitrate = if (hasVideo) format.tbr else if (format.abr > 0) format.abr else format.tbr

            val exact = when {
                hasVideo && hasAudio -> ExactFormat(
                    formatId = id,
                    ext = ext,
                    width = format.width,
                    height = format.height,
                    fps = format.fps,
                    videoCodec = vcodec,
                    audioCodec = acodec,
                    sizeBytes = size,
                    bitrateKbps = bitrate,
                    note = format.formatNote?.takeIf { it.isNotBlank() },
                    kind = FormatKind.VIDEO_WITH_AUDIO,
                    selector = id,
                    audioOnly = false,
                    mergeOutputFormat = null,
                )

                hasVideo -> ExactFormat(
                    formatId = id,
                    ext = ext,
                    width = format.width,
                    height = format.height,
                    fps = format.fps,
                    videoCodec = vcodec,
                    audioCodec = null,
                    sizeBytes = size,
                    bitrateKbps = bitrate,
                    note = format.formatNote?.takeIf { it.isNotBlank() },
                    kind = FormatKind.VIDEO_ONLY,
                    selector = "$id+bestaudio/$id",
                    audioOnly = false,
                    mergeOutputFormat = if (ext == "mp4") "mp4" else "mkv",
                )

                else -> ExactFormat(
                    formatId = id,
                    ext = ext,
                    width = format.width,
                    height = format.height,
                    fps = format.fps,
                    videoCodec = null,
                    audioCodec = acodec,
                    sizeBytes = size,
                    bitrateKbps = bitrate,
                    note = format.formatNote?.takeIf { it.isNotBlank() },
                    kind = FormatKind.AUDIO_ONLY,
                    selector = id,
                    audioOnly = true,
                    mergeOutputFormat = null,
                )
            }

            when (exact.kind) {
                FormatKind.VIDEO_WITH_AUDIO -> videoWithAudio += exact
                FormatKind.VIDEO_ONLY -> videoOnly += exact
                FormatKind.AUDIO_ONLY -> audioOnly += exact
            }
        }

        val videoOrder = compareByDescending<ExactFormat> { it.quality }
            .thenByDescending { it.width.toLong() * it.height }
            .thenByDescending { it.fps }
            .thenByDescending { it.ext == "mp4" }
            .thenByDescending { it.bitrateKbps }
        val audioOrder = compareByDescending<ExactFormat> { it.bitrateKbps }
            .thenBy { it.ext }

        return videoWithAudio.sortedWith(videoOrder) +
            videoOnly.sortedWith(videoOrder) +
            audioOnly.sortedWith(audioOrder)
    }

    /**
     * Approximate download size for a format row. Uses yt-dlp's reported
     * size when available, otherwise estimates from bitrate and duration
     * (adding an audio stream allowance for video-only DASH formats).
     * Returns 0 when there is not enough information.
     */
    fun estimatedSizeBytes(format: ExactFormat, durationSeconds: Int): Long {
        if (format.sizeBytes > 0L) return format.sizeBytes
        if (durationSeconds <= 0 || format.bitrateKbps <= 0) return 0L
        var kbps = format.bitrateKbps.toLong()
        if (format.kind == FormatKind.VIDEO_ONLY) kbps += 128L
        return kbps * 1000L / 8L * durationSeconds.toLong()
    }

    /**
     * Output template passed to yt-dlp. A custom file name applies only to
     * single-video downloads; playlists always use the title/id template.
     */
    fun outputTemplate(dirPath: String, customName: String?, playlist: Boolean): String {
        val dir = dirPath.trimEnd('/')
        if (playlist) return "$dir/%(title)s [%(id)s].%(ext)s"
        val name = sanitizeFileName(customName)
        return if (name == null) "$dir/%(title)s [%(id)s].%(ext)s"
        else "$dir/$name.%(ext)s"
    }

    /**
     * Strips path separators and characters Android rejects in file names.
     * Literal percent signs are doubled because yt-dlp treats `%` as a
     * template placeholder. Returns null when nothing usable is left.
     */
    fun sanitizeFileName(input: String?): String? =
        cleanFileName(input)?.replace("%", "%%")

    /**
     * Human-readable version of [sanitizeFileName] without yt-dlp template
     * escaping, used by the file-name editor dialog.
     */
    fun cleanFileName(input: String?): String? {
        val raw = input?.trim().orEmpty()
        if (raw.isEmpty()) return null
        var base = raw
            .replace(Regex("[\\\\/:*?\"<>|\\u0000-\\u001F]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim('.')
            .trim()
        if (base.isEmpty()) return null
        if (base.length > 100) base = base.take(100).trim()
        if (base.isEmpty()) return null
        return base
    }

    private fun baseOptions(outputTemplate: String, playlist: Boolean): MutableList<FormatOption> {
        val opts = mutableListOf<FormatOption>()
        opts += FormatOption("-o", outputTemplate)
        opts += FormatOption("--newline")
        opts += FormatOption("--no-mtime")
        // Faster start/transfer: parallel DASH/HLS fragments, chunked HTTP
        // (avoids YouTube throttling on long single connections).
        // v8 retry policy: retries are 0. Network/login failures are a
        // no-retry class (see ErrorSupport) — yt-dlp cannot know the
        // error class before it runs, so its internal retries are off
        // entirely and a dead route or login wall fails fast instead of
        // hanging through retry rounds. Trade-off, stated plainly: one
        // dropped fragment now fails the download; the manual retry
        // button resumes from the .part file instead of starting over.
        opts += FormatOption("--concurrent-fragments", "4")
        opts += FormatOption("--http-chunk-size", "10M")
        opts += FormatOption("--socket-timeout", "20")
        opts += FormatOption("--retries", "0")
        opts += FormatOption("--fragment-retries", "0")
        opts += FormatOption("--extractor-retries", "0")
        opts += FormatOption("--no-warnings")
        if (!playlist) opts += FormatOption("--no-playlist")
        return opts
    }

    private fun addVideo(opts: MutableList<FormatOption>, height: Int) {
        // res: caps the SHORT side, so vertical 1080x1920 counts as 1080p
        // (a height<= filter would wrongly exclude it).
        opts += FormatOption("-S", "res:$height")
        opts += FormatOption(
            "-f",
            "bestvideo[ext=mp4]+bestaudio[ext=m4a]/bestvideo+bestaudio/best",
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
