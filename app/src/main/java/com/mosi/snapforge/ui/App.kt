package com.mosi.snapforge.ui

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.DownloadEngine
import com.mosi.snapforge.engine.DownloadFormat
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun SnapForgeApp(vm: MainViewModel) {
    val state by vm.uiState.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }

    // Persian-first UI, right-to-left layout.
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceVariant) {
                        NavigationBarItem(
                            selected = tab == 0,
                            onClick = { tab = 0 },
                            icon = { Text("⬇", fontSize = 20.sp) },
                            label = { Text("دانلود") },
                        )
                        NavigationBarItem(
                            selected = tab == 1,
                            onClick = { tab = 1 },
                            icon = { Text("🕘", fontSize = 20.sp) },
                            label = { Text("تاریخچه") },
                        )
                        NavigationBarItem(
                            selected = tab == 2,
                            onClick = { tab = 2 },
                            icon = { Text("⚙", fontSize = 20.sp) },
                            label = { Text("تنظیمات") },
                        )
                    }
                },
            ) { padding ->
                Box(Modifier.fillMaxSize().padding(padding)) {
                    when (tab) {
                        0 -> DownloadScreen(state, vm)
                        1 -> HistoryScreen(state, vm)
                        else -> SettingsScreen(state, vm)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DownloadScreen(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("SnapForge", style = MaterialTheme.typography.headlineLarge)
        Text(
            "دانلود ویدیو و صدا از لینک — مبتنی بر yt-dlp",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        OutlinedTextField(
            value = state.url,
            onValueChange = vm::onUrlChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("لینک ویدیو") },
            leadingIcon = { Text("🔗", fontSize = 18.sp) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
        )

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            FilledTonalButton(
                onClick = {
                    val text = readClipboard(context)
                    if (text != null) {
                        vm.onUrlChange(extractUrl(text) ?: text.trim())
                    }
                },
                shape = RoundedCornerShape(50),
            ) {
                Text("چسباندن")
            }
            Button(
                onClick = vm::fetchInfo,
                enabled = state.url.isNotBlank() && !state.fetching,
                shape = RoundedCornerShape(50),
            ) {
                if (state.fetching) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("در حال بررسی…")
                } else {
                    Text("بررسی لینک")
                }
            }
        }

        if (state.enginePreparing) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(
                    "آماده‌سازی موتور دانلود…",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        state.error?.let { MessageCard(it, isError = true, onDismiss = vm::clearMessages) }
        state.statusMessage?.let { MessageCard(it, isError = false, onDismiss = vm::clearMessages) }
        state.info?.let { InfoCard(it) }

        Text("فرمت دانلود", style = MaterialTheme.typography.titleMedium)
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            DownloadFormat.entries.forEach { format ->
                FilterChip(
                    selected = state.selectedFormat == format,
                    onClick = { vm.onFormatSelect(format) },
                    label = { Text(formatLabel(format)) },
                )
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Switch(
                checked = state.playlist,
                onCheckedChange = vm::onPlaylistToggle,
                enabled = !state.downloading,
            )
            Text("دانلود کل پلی‌لیست", style = MaterialTheme.typography.bodyMedium)
        }

        if (state.downloading) {
            LinearProgressIndicator(
                progress = { state.progress / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                progressLabel(state),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = vm::cancelDownload,
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("لغو دانلود")
            }
        } else {
            Button(
                onClick = vm::startDownload,
                enabled = state.url.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(54.dp),
                shape = RoundedCornerShape(16.dp),
            ) {
                Text("دانلود", style = MaterialTheme.typography.titleMedium)
            }
        }

        Text(
            "لینک را بچسبان یا از برنامه‌های دیگر اشتراک بگذار، فرمت را انتخاب کن و دانلود کن.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessageCard(message: String, isError: Boolean, onDismiss: () -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isError) MaterialTheme.colorScheme.errorContainer
            else MaterialTheme.colorScheme.secondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 14.dp, top = 10.dp, bottom = 10.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                message,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) MaterialTheme.colorScheme.onErrorContainer
                else MaterialTheme.colorScheme.onSecondaryContainer,
            )
            TextButton(onClick = onDismiss) { Text("بستن") }
        }
    }
}

@Composable
private fun InfoCard(info: VideoInfo) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val thumbnail = info.thumbnail
            if (!thumbnail.isNullOrBlank()) {
                AsyncImage(
                    model = thumbnail,
                    contentDescription = null,
                    modifier = Modifier
                        .width(104.dp)
                        .height(68.dp)
                        .clip(RoundedCornerShape(10.dp)),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Box(
                    modifier = Modifier
                        .width(104.dp)
                        .height(68.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("🎬", fontSize = 28.sp)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    info.title ?: info.fulltitle ?: "ویدیو",
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                info.uploader?.takeIf { it.isNotBlank() }?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (info.duration > 0) {
                    Text(
                        "مدت: ${faDigits(durationLabel(info.duration))}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun HistoryScreen(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    if (state.history.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("🕘", fontSize = 42.sp)
            Spacer(Modifier.height(10.dp))
            Text("تاریخچه خالی است", style = MaterialTheme.typography.titleMedium)
            Text(
                "هر چیزی که دانلود کنی این‌جا می‌ماند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column {
                    Text("تاریخچه", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        "آخرین دانلودها — روی «باز کردن» بزن تا فایل پخش شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.history, key = { it.id }) { item ->
                HistoryCard(
                    item = item,
                    onOpen = { openDownloadedFile(context, item.path) },
                    onDelete = { vm.removeHistory(item.id) },
                )
            }
            item {
                OutlinedButton(
                    onClick = vm::clearHistory,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("پاک کردن همه")
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(item: HistoryItem, onOpen: () -> Unit, onDelete: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                item.title.ifBlank { item.url },
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    formatLabel(DownloadFormat.fromKey(item.formatKey)),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    faDigits(SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.US).format(Date(item.timestamp))),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item.path?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (item.path != null) {
                    TextButton(onClick = onOpen) { Text("باز کردن") }
                }
                TextButton(onClick = onDelete) { Text("حذف") }
            }
        }
    }
}

@Composable
private fun SettingsScreen(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("تنظیمات", style = MaterialTheme.typography.headlineMedium)

        Text("پوسته", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.themeMode == mode,
                    onClick = { vm.selectTheme(mode) },
                    label = { Text(themeLabel(mode)) },
                )
            }
        }

        SettingsCard {
            Text("موتور دانلود (yt-dlp)", style = MaterialTheme.typography.titleMedium)
            Text(
                "نسخه: " + state.engineVersion.ifBlank {
                    if (state.enginePreparing) "در حال آماده‌سازی…" else "—"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = vm::updateEngine,
                enabled = !state.engineUpdating,
                shape = RoundedCornerShape(50),
            ) {
                if (state.engineUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("در حال به‌روزرسانی…")
                } else {
                    Text("به‌روزرسانی موتور")
                }
            }
            state.engineMessage?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }

        SettingsCard {
            Text("پوشه دانلود", style = MaterialTheme.typography.titleMedium)
            Text(
                DownloadEngine.downloadDir().absolutePath,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "فایل‌ها در Downloads/SnapForge ذخیره می‌شوند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingsCard {
            Text("درباره SnapForge", style = MaterialTheme.typography.titleMedium)
            Text(
                "نسخه ${faDigits(version)} — بازنویسی تمیز و متن‌باز با Kotlin و Jetpack Compose. " +
                    "موتور دانلود yt-dlp از طریق کتابخانه youtubedl-android (مجوز GPL-3.0) و FFmpeg.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "هیچ کد یا منبعی از اپلیکیشن SnapTube در این برنامه استفاده نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text("مجوز: GPL-3.0", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}

private fun formatLabel(format: DownloadFormat): String = when (format) {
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

private fun themeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> "سیستم"
    ThemeMode.LIGHT -> "روشن"
    ThemeMode.DARK -> "تیره"
}

private fun durationLabel(seconds: Int): String {
    val total = seconds.coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

private fun progressLabel(state: DownloadUiState): String {
    val pct = faNum(state.progress.roundToInt()) + "٪"
    return if (state.etaSeconds > 0) {
        "$pct — زمان باقی‌مانده: ${faNum(state.etaSeconds)} ثانیه"
    } else {
        pct
    }
}

private fun readClipboard(context: Context): String? {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return null
    val clip = cm.primaryClip ?: return null
    if (clip.itemCount == 0) return null
    return clip.getItemAt(0).coerceToText(context)?.toString()
}

private fun extractUrl(text: String): String? =
    Regex("https?://\\S+").find(text)?.value
        ?: text.trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }

private fun openDownloadedFile(context: Context, path: String?) {
    if (path.isNullOrBlank()) return
    val file = File(path)
    if (!file.exists()) {
        Toast.makeText(context, "فایل پیدا نشد؛ ممکن است حذف شده باشد.", Toast.LENGTH_SHORT).show()
        return
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(uri, mimeType(file.name))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "برنامه‌ای برای باز کردن این فایل پیدا نشد.", Toast.LENGTH_SHORT).show()
    }
}

private fun mimeType(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "mp4", "m4v", "webm", "mkv" -> "video/*"
    "mp3" -> "audio/mpeg"
    "m4a" -> "audio/mp4"
    "opus", "ogg" -> "audio/ogg"
    "srt" -> "application/x-subrip"
    "vtt" -> "text/vtt"
    else -> "*/*"
}
