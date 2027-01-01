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

fun searchTabLabel(tab: SearchTab): String = when (tab) {
    SearchTab.SEARCH -> "جستجو"
    SearchTab.YOUTUBE -> "یوتیوب"
    SearchTab.MUSIC -> "موسیقی"
    SearchTab.MORE -> "بیشتر"
    SearchTab.SUBS -> "اشتراک‌ها"
}

fun moreSiteLabel(site: MoreSite): String = when (site) {
    MoreSite.SOUNDCLOUD -> "ساندکلاد"
    MoreSite.DAILYMOTION -> "دیلی‌موشن"
}

fun formatLabel(format: DownloadFormat): String = when (format) {
    DownloadFormat.VIDEO_1080 -> "ویدیو 1080p"
    DownloadFormat.VIDEO_720 -> "ویدیو 720p"
    DownloadFormat.VIDEO_480 -> "ویدیو 480p"
    DownloadFormat.AUDIO_MP3 -> "صدا MP3"
    DownloadFormat.AUDIO_M4A -> "صدا M4A"
    DownloadFormat.AUDIO_OPUS -> "صدا OPUS"
    DownloadFormat.BEST -> "بهترین کیفیت"
    DownloadFormat.SMALLEST -> "کم‌حجم‌ترین"
    DownloadFormat.SUBTITLES -> "فقط زیرنویس"
    DownloadFormat.THUMBNAIL -> "تصویر کاور (JPG)"
}

fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "سیستم"
    ThemeMode.LIGHT -> "روشن"
    ThemeMode.DARK -> "تیره"
}

fun durationLabel(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

fun progressLabel(progress: Float, etaSeconds: Long): String {
    val pct = faNum(progress.roundToInt()) + "٪"
    return if (etaSeconds > 0) {
        "$pct — زمان باقی‌مانده: ${faNum(etaSeconds)} ثانیه"
    } else {
        pct
    }
}

/** Always renders sizes in MB or GB (never KB). */
fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "نامشخص"
    bytes >= 1024L * 1024L * 1024L ->
        faDigits(String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0)))
    bytes >= 10L * 1024L * 1024L ->
        faDigits(String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0)))
    else ->
        faDigits(String.format(Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0)))
}

fun formatDate(timestamp: Long): String =
    if (timestamp <= 0L) "—"
    else faDigits(SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(timestamp)))

fun exactFormatTitle(format: ExactFormat): String = when (format.kind) {
    FormatKind.AUDIO_ONLY -> "صدا ${format.ext.uppercase(Locale.US)}"
    else -> buildString {
        if (format.height > 0) append("${faNum(format.height)}p") else append("ویدیو")
        if (format.fps > 30) append(faNum(format.fps))
    }
}

fun exactFormatLabel(format: ExactFormat): String = when (format.kind) {
    FormatKind.AUDIO_ONLY -> "صدا ${format.ext.uppercase(Locale.US)}"
    FormatKind.VIDEO_WITH_AUDIO ->
        "${if (format.height > 0) "${faNum(format.height)}p" else "ویدیو"} • ${format.ext.uppercase(Locale.US)}"
    FormatKind.VIDEO_ONLY ->
        "${if (format.height > 0) "${faNum(format.height)}p" else "ویدیو"} • ${format.ext.uppercase(Locale.US)} + بهترین صدا"
}

fun exactFormatKindLabel(kind: FormatKind): String = when (kind) {
    FormatKind.VIDEO_WITH_AUDIO -> "ویدیو + صدا"
    FormatKind.VIDEO_ONLY -> "ویدیو بدون صدا + بهترین صدا"
    FormatKind.AUDIO_ONLY -> "صدا"
}

fun exactFormatDetail(format: ExactFormat): String {
    val parts = ArrayList<String>()
    parts += format.ext.uppercase(Locale.US)
    if (format.kind != FormatKind.AUDIO_ONLY && format.width > 0 && format.height > 0) {
        parts += "${faNum(format.width)}×${faNum(format.height)}"
    }
    format.videoCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    format.audioCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    if (format.sizeBytes > 0L) parts += formatBytes(format.sizeBytes)
    parts += "ID ${format.formatId}"
    return parts.joinToString(" • ")
}

/** Size label for a format row: exact size when known, otherwise an estimate. */
fun formatSizeLabel(format: ExactFormat, durationSeconds: Int): String {
    val estimated = com.mosi.snapforge.engine.FormatSpec.estimatedSizeBytes(format, durationSeconds)
    if (estimated <= 0L) return "نامشخص"
    val prefix = if (format.sizeBytes > 0L) "" else "≈ "
    return prefix + formatBytes(estimated)
}

/** Compact secondary line for a format row (size is shown separately). */
fun exactFormatInfo(format: ExactFormat): String {
    val parts = ArrayList<String>()
    parts += exactFormatKindLabel(format.kind)
    if (format.kind != FormatKind.AUDIO_ONLY && format.width > 0 && format.height > 0) {
        parts += "${faNum(format.width)}×${faNum(format.height)}"
    }
    if (format.kind == FormatKind.AUDIO_ONLY) {
        format.audioCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    } else {
        format.videoCodec?.substringBefore('.')?.takeIf { it.isNotBlank() }?.let { parts += it }
    }
    format.fps.takeIf { it > 30 }?.let { parts += "${faNum(it)}fps" }
    format.note?.takeIf { it.isNotBlank() }?.let { parts += it }
    return parts.joinToString(" • ")
}

fun historyFormatLabel(label: String): String {
    val preset = DownloadFormat.entries.firstOrNull { it.key == label }
    return if (preset != null) formatLabel(preset) else label.ifBlank { "دانلود" }
}

enum class HistoryKind { VIDEO, AUDIO, IMAGE, OTHER }

fun historyKind(item: HistoryItem): HistoryKind = mediaKind(item.path, item.formatLabel)

/** Classifies a download by file extension (when known) or format label. */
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

fun historyKindLabel(kind: HistoryKind): String = when (kind) {
    HistoryKind.VIDEO -> "ویدیو"
    HistoryKind.AUDIO -> "صدا"
    HistoryKind.IMAGE -> "تصویر"
    HistoryKind.OTHER -> "فایل"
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

fun openDownloadedFile(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    val file = File(path)
    if (!file.exists()) {
        Toast.makeText(context, "فایل پیدا نشد؛ ممکن است حذف شده باشد.", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mimeType(file.name))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(intent)
    }.onFailure {
        Toast.makeText(context, "برنامه‌ای برای باز کردن این فایل پیدا نشد.", Toast.LENGTH_SHORT).show()
    }
}

fun shareDownloadedFile(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    val file = File(path)
    if (!file.exists()) {
        Toast.makeText(context, "فایل پیدا نشد؛ ممکن است حذف شده باشد.", Toast.LENGTH_SHORT).show()
        return
    }
    runCatching {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND)
            .setType(mimeType(file.name))
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری فایل"))
    }.onFailure {
        Toast.makeText(context, "برنامه‌ای برای اشتراک‌گذاری این فایل پیدا نشد.", Toast.LENGTH_SHORT).show()
    }
}

fun copyText(context: Context, text: String, toast: String = "کپی شد.") {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    runCatching { cm.setPrimaryClip(ClipData.newPlainText("SnapForge", text)) }
        .onSuccess { Toast.makeText(context, toast, Toast.LENGTH_SHORT).show() }
}

fun shareText(context: Context, text: String) {
    runCatching {
        val intent = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        context.startActivity(Intent.createChooser(intent, "اشتراک‌گذاری"))
    }.onFailure {
        Toast.makeText(context, "برنامه‌ای برای اشتراک‌گذاری پیدا نشد.", Toast.LENGTH_SHORT).show()
    }
}

fun openUrl(context: Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }.onFailure {
        Toast.makeText(context, "برنامه‌ای برای باز کردن لینک پیدا نشد.", Toast.LENGTH_SHORT).show()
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
