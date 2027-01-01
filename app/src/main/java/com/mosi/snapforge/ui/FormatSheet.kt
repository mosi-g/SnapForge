package com.mosi.snapforge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosi.snapforge.engine.DownloadFormat
import com.mosi.snapforge.engine.DownloadSelection
import com.mosi.snapforge.engine.ExactFormat
import com.mosi.snapforge.engine.FormatKind
import com.mosi.snapforge.engine.FormatSpec
import com.yausername.youtubedl_android.mapper.VideoInfo
import java.util.Locale

private enum class FormatMediaType(val label: String, val key: String) {
    VIDEO("ویدیو", "video"),
    AUDIO("صدا", "audio"),
    PICTURE("تصویر", "picture"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormatSheet(
    info: VideoInfo,
    state: DownloadUiState,
    vm: MainViewModel,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val exact = remember(info) { FormatSpec.exactFormats(info) }
    val videoFormats = remember(exact) { exact.filter { it.kind != FormatKind.AUDIO_ONLY } }
    val audioFormats = remember(exact) { exact.filter { it.kind == FormatKind.AUDIO_ONLY } }
    val defaultVideoId = remember(videoFormats) { defaultVideoFormat(videoFormats)?.formatId.orEmpty() }
    val defaultAudioId = remember(audioFormats) { defaultAudioFormat(audioFormats)?.formatId.orEmpty() }

    var mediaType by remember(info) {
        mutableStateOf(
            when {
                state.lastMediaType == FormatMediaType.PICTURE.key -> FormatMediaType.PICTURE
                state.lastMediaType == FormatMediaType.AUDIO.key && audioFormats.isNotEmpty() ->
                    FormatMediaType.AUDIO
                videoFormats.isNotEmpty() -> FormatMediaType.VIDEO
                audioFormats.isNotEmpty() -> FormatMediaType.AUDIO
                else -> FormatMediaType.PICTURE
            }
        )
    }
    var selectedVideoId by remember(info) {
        mutableStateOf(
            videoFormats.firstOrNull { it.formatId == state.lastFormatId }?.formatId
                ?: defaultVideoId
        )
    }
    var selectedAudioId by remember(info) {
        mutableStateOf(
            audioFormats.firstOrNull { it.formatId == state.lastFormatId }?.formatId
                ?: defaultAudioId
        )
    }
    var presetKey by remember(info) {
        mutableStateOf(
            DownloadFormat.entries.firstOrNull { it.key == state.lastPresetKey }?.key
                ?: DownloadFormat.VIDEO_720.key
        )
    }
    var customName by remember(info) { mutableStateOf<String?>(null) }
    var showFileNameDialog by remember(info) { mutableStateOf(false) }

    val title = info.title?.takeIf { it.isNotBlank() }
        ?: info.fulltitle?.takeIf { it.isNotBlank() }
        ?: "ویدیو"
    val fileNameDisplay = customName ?: FormatSpec.cleanFileName(title) ?: "video"
    val displayedFormats = when (mediaType) {
        FormatMediaType.VIDEO -> videoFormats
        FormatMediaType.AUDIO -> audioFormats
        FormatMediaType.PICTURE -> emptyList()
    }

    val chosenSizeBytes: Long = when {
        exact.isEmpty() || mediaType == FormatMediaType.PICTURE -> 0L
        mediaType == FormatMediaType.VIDEO -> videoFormats
            .firstOrNull { it.formatId == selectedVideoId }
            ?.let { FormatSpec.estimatedSizeBytes(it, info.duration) } ?: 0L
        else -> audioFormats
            .firstOrNull { it.formatId == selectedAudioId }
            ?.let { FormatSpec.estimatedSizeBytes(it, info.duration) } ?: 0L
    }

    val chosenSelection: DownloadSelection? = if (exact.isEmpty()) {
        val preset = DownloadFormat.fromKey(presetKey)
        DownloadSelection(
            label = formatLabel(preset),
            presetKey = preset.key,
            customFileName = customName,
            mediaType = presetMediaType(preset).key,
        )
    } else {
        when (mediaType) {
            FormatMediaType.PICTURE -> DownloadSelection(
                label = formatLabel(DownloadFormat.THUMBNAIL),
                presetKey = DownloadFormat.THUMBNAIL.key,
                customFileName = customName,
                mediaType = FormatMediaType.PICTURE.key,
            )
            FormatMediaType.VIDEO -> videoFormats.firstOrNull { it.formatId == selectedVideoId }
                ?.let { format ->
                    DownloadSelection(
                        label = exactFormatLabel(format),
                        formatSelector = format.selector,
                        audioOnly = format.audioOnly,
                        mergeOutputFormat = format.mergeOutputFormat,
                        customFileName = customName,
                        mediaType = FormatMediaType.VIDEO.key,
                        formatId = format.formatId,
                        allowUnplayable = state.infoAllowUnplayable,
                    )
                }
            FormatMediaType.AUDIO -> audioFormats.firstOrNull { it.formatId == selectedAudioId }
                ?.let { format ->
                    DownloadSelection(
                        label = exactFormatLabel(format),
                        formatSelector = format.selector,
                        audioOnly = format.audioOnly,
                        mergeOutputFormat = format.mergeOutputFormat,
                        customFileName = customName,
                        mediaType = FormatMediaType.AUDIO.key,
                        formatId = format.formatId,
                        allowUnplayable = state.infoAllowUnplayable,
                    )
                }
        }
    }

    ModalBottomSheet(
        onDismissRequest = vm::closeFormatSheet,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp),
        ) {
            Text("دانلود", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(10.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RemoteThumbnail(info.thumbnail, Modifier.width(112.dp).height(63.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    info.uploader?.takeIf { it.isNotBlank() }?.let { uploader ->
                        Text(
                            uploader,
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
            Spacer(Modifier.height(8.dp))

            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(
                    checked = state.playlist,
                    onCheckedChange = vm::onPlaylistToggle,
                )
                Spacer(Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("دانلود کل پلی‌لیست", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "اگر لینک پلی‌لیست یا کانال باشد",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (exact.isNotEmpty()) {
                Text(
                    "دریافت به‌صورت",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MediaTypeCard(
                        icon = AppIcons.Video,
                        title = FormatMediaType.VIDEO.label,
                        desc = "${faNum(videoFormats.size)} فرمت",
                        selected = mediaType == FormatMediaType.VIDEO,
                        enabled = videoFormats.isNotEmpty(),
                        onClick = { mediaType = FormatMediaType.VIDEO },
                        modifier = Modifier.weight(1f),
                    )
                    MediaTypeCard(
                        icon = AppIcons.Music,
                        title = FormatMediaType.AUDIO.label,
                        desc = "${faNum(audioFormats.size)} فرمت",
                        selected = mediaType == FormatMediaType.AUDIO,
                        enabled = audioFormats.isNotEmpty(),
                        onClick = { mediaType = FormatMediaType.AUDIO },
                        modifier = Modifier.weight(1f),
                    )
                    MediaTypeCard(
                        icon = AppIcons.Image,
                        title = FormatMediaType.PICTURE.label,
                        desc = "کاور JPG",
                        selected = mediaType == FormatMediaType.PICTURE,
                        enabled = true,
                        onClick = { mediaType = FormatMediaType.PICTURE },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(8.dp))

                if (mediaType == FormatMediaType.PICTURE) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                "دانلود تصویر کاور",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                "تصویر کاور ویدیو با کیفیت اصلی به صورت JPG در پوشه دانلود ذخیره می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "فرمت دقیق",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${faNum(displayedFormats.size)} گزینه",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 250.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(displayedFormats, key = { it.formatId }) { format ->
                            val selected = when (mediaType) {
                                FormatMediaType.VIDEO -> format.formatId == selectedVideoId
                                FormatMediaType.AUDIO -> format.formatId == selectedAudioId
                                FormatMediaType.PICTURE -> false
                            }
                            FormatRow(
                                format = format,
                                durationSeconds = info.duration,
                                selected = selected,
                                onClick = {
                                    when (mediaType) {
                                        FormatMediaType.VIDEO -> selectedVideoId = format.formatId
                                        FormatMediaType.AUDIO -> selectedAudioId = format.formatId
                                        FormatMediaType.PICTURE -> Unit
                                    }
                                },
                            )
                        }
                        if (displayedFormats.isEmpty()) {
                            item {
                                Text(
                                    "فرمتی در این دسته وجود ندارد.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(12.dp),
                                )
                            }
                        }
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            "فهرست فرمت‌های آماده",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            "فهرست دقیق فرمت‌ها برای این لینک در دسترس نبود؛ یکی از گزینه‌های زیر را انتخاب کن. " +
                                "اگر این محتوا DRM داشته باشد (فیلم پولی/اشتراکی)، هیچ‌کدام دانلود نمی‌شود و فقط پخش در سایت رسمی ممکن است.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "کیفیت / فرمت",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${faNum(DownloadFormat.entries.size)} گزینه",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 250.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    items(DownloadFormat.entries, key = { it.key }) { preset ->
                        PresetRow(
                            preset = preset,
                            selected = presetKey == preset.key,
                            onClick = { presetKey = preset.key },
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))
            Surface(
                onClick = { showFileNameDialog = true },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        AppIcons.Edit,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            "نام فایل",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            fileNameDisplay,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    AppIcons.Settings,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "به خاطر بسپار",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f),
                )
                Switch(
                    checked = state.rememberChoice,
                    onCheckedChange = vm::setRememberChoice,
                )
            }
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = { chosenSelection?.let(vm::enqueueSelection) },
                enabled = chosenSelection != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = RoundedCornerShape(14.dp),
            ) {
                Text(
                    if (chosenSizeBytes > 0L) "دانلود • ${formatBytes(chosenSizeBytes)}" else "دانلود",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "فایل در Downloads/SnapForge ذخیره می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.navigationBarsPadding().height(10.dp))
        }
    }

    if (showFileNameDialog) {
        FileNameDialog(
            initial = fileNameDisplay,
            onDismiss = { showFileNameDialog = false },
            onConfirm = { name ->
                customName = name.trim().takeIf { it.isNotEmpty() }
                showFileNameDialog = false
            },
        )
    }
}

private fun defaultVideoFormat(formats: List<ExactFormat>): ExactFormat? =
    formats.firstOrNull {
        it.kind == FormatKind.VIDEO_WITH_AUDIO && it.height in 1..1080 && it.ext == "mp4"
    }
        ?: formats.firstOrNull { it.kind == FormatKind.VIDEO_WITH_AUDIO && it.height in 1..1080 }
        ?: formats.firstOrNull { it.height in 1..1080 }
        ?: formats.firstOrNull()

private fun defaultAudioFormat(formats: List<ExactFormat>): ExactFormat? = formats.firstOrNull()

private fun presetMediaType(preset: DownloadFormat): FormatMediaType = when (preset) {
    DownloadFormat.THUMBNAIL -> FormatMediaType.PICTURE
    DownloadFormat.AUDIO_MP3, DownloadFormat.AUDIO_M4A, DownloadFormat.AUDIO_OPUS ->
        FormatMediaType.AUDIO
    else -> FormatMediaType.VIDEO
}

@Composable
private fun MediaTypeCard(
    icon: ImageVector,
    title: String,
    desc: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        selected -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(14.dp),
        color = when {
            !enabled -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            selected -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        contentColor = contentColor,
        border = if (selected) BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Text(
                    title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                Icon(
                    if (selected) AppIcons.CheckCircle else AppIcons.RadioUnchecked,
                    contentDescription = null,
                    tint = if (selected) contentColor else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                desc,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.72f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun FormatRow(
    format: ExactFormat,
    durationSeconds: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (format.kind == FormatKind.AUDIO_ONLY) AppIcons.Music else AppIcons.Video,
                contentDescription = null,
                tint = content.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    exactFormatTitle(format),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = content,
                    maxLines = 1,
                )
                Surface(
                    shape = RoundedCornerShape(4.dp),
                    color = if (selected) content.copy(alpha = 0.12f)
                    else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = content,
                ) {
                    Text(
                        format.ext.uppercase(Locale.US),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                    )
                }
            }
            Text(
                exactFormatInfo(format),
                style = MaterialTheme.typography.bodySmall,
                color = content.copy(alpha = 0.72f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Column(
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = if (selected) content.copy(alpha = 0.10f)
                else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = content,
            ) {
                Text(
                    formatSizeLabel(format, durationSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                )
            }
            Icon(
                if (selected) AppIcons.CheckCircle else AppIcons.RadioUnchecked,
                contentDescription = null,
                tint = if (selected) content else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun presetDescription(preset: DownloadFormat): String = when (preset) {
    DownloadFormat.VIDEO_1080 -> "بهترین ویدیو تا کیفیت 1080p"
    DownloadFormat.VIDEO_720 -> "ویدیو تا کیفیت 720p"
    DownloadFormat.VIDEO_480 -> "ویدیو تا کیفیت 480p"
    DownloadFormat.AUDIO_MP3 -> "استخراج صدا با تبدیل به MP3"
    DownloadFormat.AUDIO_M4A -> "استخراج صدا با تبدیل به M4A"
    DownloadFormat.AUDIO_OPUS -> "استخراج صدا با تبدیل به OPUS"
    DownloadFormat.BEST -> "بهترین کیفیت موجود سایت"
    DownloadFormat.SMALLEST -> "کم‌حجم‌ترین گزینه موجود"
    DownloadFormat.SUBTITLES -> "دانلود فقط زیرنویس (SRT)"
    DownloadFormat.THUMBNAIL -> "دانلود تصویر کاور به صورت JPG"
}

@Composable
private fun PresetRow(
    preset: DownloadFormat,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    val icon = when (preset) {
        DownloadFormat.AUDIO_MP3, DownloadFormat.AUDIO_M4A, DownloadFormat.AUDIO_OPUS ->
            AppIcons.Music
        DownloadFormat.THUMBNAIL -> AppIcons.Image
        DownloadFormat.SUBTITLES -> AppIcons.DownloadTray
        else -> AppIcons.Video
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(container)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)
                    else MaterialTheme.colorScheme.surfaceVariant
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = content.copy(alpha = 0.85f),
                modifier = Modifier.size(18.dp),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                formatLabel(preset),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = content,
                maxLines = 1,
            )
            Text(
                presetDescription(preset),
                style = MaterialTheme.typography.bodySmall,
                color = content.copy(alpha = 0.72f),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Icon(
            if (selected) AppIcons.CheckCircle else AppIcons.RadioUnchecked,
            contentDescription = null,
            tint = if (selected) content else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun FileNameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var draft by remember(initial) { mutableStateOf(initial) }
    var error by remember(initial) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("نام فایل") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = draft,
                    onValueChange = {
                        draft = it
                        error = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = error,
                    placeholder = { Text("نام فایل را وارد کن") },
                )
                if (error) {
                    Text(
                        "نام فایل نمی‌تواند خالی باشد.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            SnapTextButton(
                text = "ذخیره",
                onClick = {
                    if (draft.trim().isEmpty()) error = true else onConfirm(draft)
                },
            )
        },
        dismissButton = {
            SnapTextButton(text = "انصراف", onClick = onDismiss)
        },
    )
}
