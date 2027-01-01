package com.mosi.snapforge.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.core.content.FileProvider
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.DownloadFormat
import com.mosi.snapforge.engine.ExactFormat
import com.mosi.snapforge.engine.FormatKind
import com.mosi.snapforge.engine.MoreSite
import com.mosi.snapforge.engine.SearchTab
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun searchTabLabel(strings: SnapStrings, tab: SearchTab): String = when (tab) {
    SearchTab.SEARCH -> strings.search
    SearchTab.YOUTUBE -> strings.youtube
    SearchTab.MUSIC -> strings.music
    SearchTab.MORE -> strings.more
    SearchTab.SUBS -> strings.subscriptions
}

fun moreSiteLabel(strings: SnapStrings, site: MoreSite): String = when (site) {
    MoreSite.SOUNDCLOUD -> strings.soundcloud
    MoreSite.DAILYMOTION -> strings.dailymotion
}

fun formatLabel(strings: SnapStrings, format: DownloadFormat): String = when (format) {
    DownloadFormat.VIDEO_1080 -> "${strings.video} 1080p"
    DownloadFormat.VIDEO_720 -> "${strings.video} 720p"
    DownloadFormat.VIDEO_480 -> "${strings.video} 480p"
    DownloadFormat.AUDIO_MP3 -> "${strings.audio} MP3"
    DownloadFormat.AUDIO_M4A -> "${strings.audio} M4A"
    DownloadFormat.AUDIO_OPUS -> "${strings.audio} OPUS"
    DownloadFormat.BEST -> strings.bestQuality
    DownloadFormat.SMALLEST -> strings.smallest
    DownloadFormat.SUBTITLES -> strings.subtitlesOnly
    DownloadFormat.THUMBNAIL -> strings.coverPictureJpg
}

fun themeLabel(strings: SnapStrings, mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> strings.themeSystem
    ThemeMode.LIGHT -> strings.themeLight
    ThemeMode.DARK -> strings.themeDark
}

fun durationLabel(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun progressLabel(strings: SnapStrings, progress: Float, etaSeconds: Long): String {
    val pct = strings.percent(progress.roundToInt())
    return if (etaSeconds > 0) {
        strings.progressWithEta(pct, etaSeconds)
    } else {
        pct
    }
}

/** Always renders sizes in MB or GB (never KB). */
fun formatBytes(strings: SnapStrings, bytes: Long): String = when {
    bytes <= 0L -> strings.unknown
    bytes >= 1024L * 1024L * 1024L ->
        strings.digits(String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0)))
    bytes >= 10L * 1024L * 1024L ->
        strings.digits(String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0)))
    else ->
        strings.digits(String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0)))
}

fun formatDate(strings: SnapStrings, timestamp: Long): String =
    if (timestamp <= 0L) "—"
    else strings.digits(SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(timestamp)))

fun exactFormatTitle(strings: SnapStrings, format: ExactFormat): String = when (format.kind) {
    FormatKind.AUDIO_ONLY -> "${strings.audio} ${format.ext.uppercase(Locale.US)}"
    else -> buildString {
        if (format.quality > 0) append("${strings.num(format.quality)}p") else append(strings.video)
        if (format.fps > 30) append(strings.num(format.fps))
    }
}

fun exactFormatLabel(strings: SnapStrings, format: ExactFormat): String = when (format.kind) {
    FormatKind.AUDIO_ONLY -> "${strings.audio} ${format.ext.uppercase(Locale.US)}"
    FormatKind.VIDEO_WITH_AUDIO ->
        "${if (format.quality > 0) "${strings.num(format.quality)}p" else strings.video} • ${format.ext.uppercase(Locale.US)}"
    FormatKind.VIDEO_ONLY ->
        "${if (format.quality > 0) "${strings.num(format.quality)}p" else strings.video} • ${format.ext.uppercase(Locale.US)} + ${strings.bestAudio}"
}

fun exactFormatKindLabel(strings: SnapStrings, kind: FormatKind): String = when (kind) {
    FormatKind.VIDEO_WITH_AUDIO -> strings.videoPlusAudio
    FormatKind.VIDEO_ONLY -> strings.videoNoAudioPlusBest
    FormatKind.AUDIO_ONLY -> strings.audio
}

fun exactFormatDetail(strings: SnapStrings, format: ExactFormat): String {
    val parts = ArrayList<String>()
    parts += format.ext.uppercase(Locale.US)
    if (format.kind != FormatKind.AUDIO_ONLY && format.width > 0 && format.height > 0) {
        parts += "${strings.num(format.width)}×${strings.num(format.height)}"
    }
    format.videoCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    format.audioCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    if (format.sizeBytes > 0L) parts += formatBytes(strings, format.sizeBytes)
    parts += "ID ${format.formatId}"
    return parts.joinToString(" • ")
}

/** Size label for a format row: exact size when known, otherwise an estimate. */
fun formatSizeLabel(strings: SnapStrings, format: ExactFormat, durationSeconds: Int): String {
    val estimated = com.mosi.snapforge.engine.FormatSpec.estimatedSizeBytes(format, durationSeconds)
    if (estimated <= 0L) return strings.unknown
    val prefix = if (format.sizeBytes > 0L) "" else "≈ "
    return prefix + formatBytes(strings, estimated)
}

/** Compact secondary line for a format row (size is shown separately). */
fun exactFormatInfo(strings: SnapStrings, format: ExactFormat): String {
    val parts = ArrayList<String>()
    parts += exactFormatKindLabel(strings, format.kind)
    if (format.kind != FormatKind.AUDIO_ONLY && format.width > 0 && format.height > 0) {
        parts += "${strings.num(format.width)}×${strings.num(format.height)}"
    }
    if (format.kind == FormatKind.AUDIO_ONLY) {
        format.audioCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    } else {
        format.videoCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    }
    format.fps.takeIf { it > 30 }?.let { parts += "${strings.num(it)}fps" }
    format.note?.replace(Regex("^\\d{3,4}p\\b\\s*"), "")?.trim()
        ?.takeIf { it.isNotBlank() }?.let { parts += it }
    return parts.joinToString(" • ")
}

fun historyFormatLabel(strings: SnapStrings, label: String): String {
    val preset = DownloadFormat.entries.firstOrNull { it.key == label }
    return if (preset != null) formatLabel(strings, preset) else label.ifBlank { strings.tabDownload }
}

enum class HistoryKind { VIDEO, AUDIO, IMAGE, OTHER }

fun historyKind(item: HistoryItem): HistoryKind = mediaKind(item.path, item.formatLabel)

/** Classifies a download by file extension (when known) or format label.
 * The Persian substrings below match labels persisted by older/FA
 * installs; they are matching keys, not displayed text. */
fun mediaKind(path: String?, formatLabel: String): HistoryKind {
    val ext = path?.substringAfterLast('.', "")?.lowercase(Locale.US).orEmpty()
    val fromPath = when (ext) {
        "mp4", "mkv", "webm", "m4v", "3gp", "flv", "mov" -> HistoryKind.VIDEO
        "mp3", "m4a", "opus", "ogg", "wav", "flac", "aac" -> HistoryKind.AUDIO
        "jpg", "jpeg", "png", "webp" -> HistoryKind.IMAGE
        "srt", "vtt", "ass" -> HistoryKind.OTHER
        else -> null
    }
    if (fromPath != null) return fromPath
    val label = formatLabel.lowercase(Locale.US)
    return when {
        label.contains("صدا") || label.contains("audio") || label.contains("mp3") ||
            label.contains("m4a") || label.contains("opus") -> HistoryKind.AUDIO
        label.contains("تصویر") || label.contains("thumbnail") ||
            label.contains("picture") -> HistoryKind.IMAGE
        label.contains("زیرنویس") || label.contains("subtitle") -> HistoryKind.OTHER
        else -> HistoryKind.VIDEO
    }
}

fun historyKindLabel(strings: SnapStrings, kind: HistoryKind): String = when (kind) {
    HistoryKind.VIDEO -> strings.video
    HistoryKind.AUDIO -> strings.audio
    HistoryKind.IMAGE -> strings.picture
    HistoryKind.OTHER -> strings.file
}

fun readClipboard(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

fun extractUrl(text: String): String? =
    Regex("https?://\\S+").find(text.trim())?.value
        ?.trimEnd(',', '.', '،', '؛', ')', ']', '}', '"', '\'')

fun openDownloadedFile(context: Context, strings: SnapStrings, path: String?) {
    if (path.isNullOrBlank()) return
    val file = File(path)
    if (!file.exists()) {
        Toast.makeText(context, strings.fileNotFound, Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType(file.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, strings.noAppOpenFile, Toast.LENGTH_SHORT).show()
    }
}

fun shareDownloadedFile(context: Context, strings: SnapStrings, path: String?) {
    if (path.isNullOrBlank()) return
    val file = File(path)
    if (!file.exists()) {
        Toast.makeText(context, strings.fileNotFound, Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND)
            .setType(mimeType(file.name))
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, strings.shareFile))
    }.onFailure {
        Toast.makeText(context, strings.noAppShareFile, Toast.LENGTH_SHORT).show()
    }
}

fun copyText(context: Context, strings: SnapStrings, text: String, toast: String = strings.copied) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    runCatching { cm.setPrimaryClip(ClipData.newPlainText("SnapForge", text)) }
        .onSuccess { Toast.makeText(context, toast, Toast.LENGTH_SHORT).show() }
}

fun shareText(context: Context, strings: SnapStrings, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, strings.share))
    }.onFailure {
        Toast.makeText(context, strings.noAppShare, Toast.LENGTH_SHORT).show()
    }
}

fun openUrl(context: Context, strings: SnapStrings, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, strings.noAppOpenLink, Toast.LENGTH_SHORT).show()
    }
}

private fun mimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
    "mp4", "m4v", "webm", "mkv", "3gp", "mov", "flv" -> "video/*"
    "mp3" -> "audio/mpeg"
    "m4a", "aac" -> "audio/mp4"
    "opus", "ogg" -> "audio/ogg"
    "wav" -> "audio/wav"
    "flac" -> "audio/flac"
    "jpg", "jpeg", "png", "webp" -> "image/*"
    "srt" -> "application/x-subrip"
    "vtt" -> "text/vtt"
    else -> "*/*"
}
