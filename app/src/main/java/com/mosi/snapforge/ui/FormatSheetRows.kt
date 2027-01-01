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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.mosi.snapforge.engine.ExactFormat
import com.mosi.snapforge.engine.FormatKind
import java.util.Locale

internal fun defaultVideoFormat(formats: List<ExactFormat>): ExactFormat? =
    formats.firstOrNull {
        it.kind == FormatKind.VIDEO_WITH_AUDIO && it.quality in 1..1080 && it.ext == "mp4"
    }
        ?: formats.firstOrNull { it.kind == FormatKind.VIDEO_WITH_AUDIO && it.quality in 1..1080 }
        ?: formats.firstOrNull { it.quality in 1..1080 }
        ?: formats.firstOrNull()

internal fun defaultAudioFormat(formats: List<ExactFormat>): ExactFormat? = formats.firstOrNull()

internal fun presetMediaType(preset: DownloadFormat): FormatMediaType = when (preset) {
    DownloadFormat.THUMBNAIL -> FormatMediaType.PICTURE
    DownloadFormat.AUDIO_MP3, DownloadFormat.AUDIO_M4A, DownloadFormat.AUDIO_OPUS ->
        FormatMediaType.AUDIO
    else -> FormatMediaType.VIDEO
}

@Composable
internal fun MediaTypeCard(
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
internal fun FormatRow(
    format: ExactFormat,
    durationSeconds: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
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
                    exactFormatTitle(strings, format),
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
                exactFormatInfo(strings, format),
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
                    formatSizeLabel(strings, format, durationSeconds),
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

internal fun presetDescription(strings: SnapStrings, preset: DownloadFormat): String = when (preset) {
    DownloadFormat.VIDEO_1080 -> strings.descVideo1080
    DownloadFormat.VIDEO_720 -> strings.descVideo720
    DownloadFormat.VIDEO_480 -> strings.descVideo480
    DownloadFormat.AUDIO_MP3 -> strings.descMp3
    DownloadFormat.AUDIO_M4A -> strings.descM4a
    DownloadFormat.AUDIO_OPUS -> strings.descOpus
    DownloadFormat.BEST -> strings.descBest
    DownloadFormat.SMALLEST -> strings.descSmallest
    DownloadFormat.SUBTITLES -> strings.descSubtitles
    DownloadFormat.THUMBNAIL -> strings.descThumbnail
}

@Composable
internal fun PresetRow(
    preset: DownloadFormat,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val strings = LocalStrings.current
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
                formatLabel(strings, preset),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = content,
                maxLines = 1,
            )
            Text(
                presetDescription(strings, preset),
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
internal fun FileNameDialog(
    initial: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val strings = LocalStrings.current
    var draft by remember(initial) { mutableStateOf(initial) }
    var error by remember(initial) { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.fileName) },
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
                    placeholder = { Text(strings.enterFileName) },
                )
                if (error) {
                    Text(
                        strings.fileNameEmpty,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            SnapTextButton(
                text = strings.save,
                onClick = {
                    if (draft.trim().isEmpty()) error = true else onConfirm(draft)
                },
            )
        },
        dismissButton = {
            SnapTextButton(text = strings.cancel, onClick = onDismiss)
        },
    )
}
