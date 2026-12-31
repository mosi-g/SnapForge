package com.mosi.snapforge.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.content.FileProvider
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

fun formatBytes(bytes: Long): String = when {
    bytes <= 0L -> "نامشخص"
    bytes >= 1024L * 1024L * 1024L ->
        faDigits(String.format(Locale.US, "%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0)))
    bytes >= 1024L * 1024L ->
        faDigits(String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0)))
    bytes >= 1024L -> faDigits(String.format(Locale.US, "%.0f KB", bytes / 1024.0))
    else -> faDigits("$bytes B")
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
    FormatKind.AUDIO_ONLY -> buildString {
        append("صدا ")
        append(format.ext.uppercase(Locale.US))
        if (format.bitrateKbps > 0) append(" • ${faNum(format.bitrateKbps)}kbps")
    }
    FormatKind.VIDEO_WITH_AUDIO ->
        "${if (format.height > 0) "${faNum(format.height)}p" else "ویدیو"} • ${format.ext.uppercase(Locale.US)}"
    FormatKind.VIDEO_ONLY ->
        "${if (format.height > 0) "${faNum(format.height)}p" else "ویدیو"} • ${format.ext.uppercase(Locale.US)} + بهترین صدا"
}

fun exactFormatKindLabel(kind: FormatKind): String = when (kind) {
    FormatKind.VIDEO_WITH_AUDIO -> "ویدیو + صدا"
    FormatKind.VIDEO_ONLY -> "ویدیو فقط (+ بهترین صدا)"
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
    if (format.kind == FormatKind.AUDIO_ONLY && format.bitrateKbps > 0) {
        parts += "${faNum(format.bitrateKbps)}kbps"
    }
    if (format.sizeBytes > 0L) parts += formatBytes(format.sizeBytes)
    parts += "ID ${format.formatId}"
    return parts.joinToString(" • ")
}

fun historyFormatLabel(label: String): String {
    val preset = DownloadFormat.entries.firstOrNull { it.key == label }
    return if (preset != null) formatLabel(preset) else label.ifBlank { "دانلود" }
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

private fun mimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
    "mp4", "m4v", "webm", "mkv" -> "video/*"
    "mp3" -> "audio/mpeg"
    "m4a" -> "audio/mp4"
    "opus", "ogg" -> "audio/ogg"
    "srt" -> "application/x-subrip"
    "vtt" -> "text/vtt"
    else -> "*/*"
}
