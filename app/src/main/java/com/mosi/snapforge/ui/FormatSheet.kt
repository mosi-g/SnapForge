package com.mosi.snapforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosi.snapforge.engine.DownloadFormat
import com.mosi.snapforge.engine.DownloadSelection
import com.mosi.snapforge.engine.ExactFormat
import com.mosi.snapforge.engine.FormatKind
import com.mosi.snapforge.engine.FormatSpec
import com.yausername.youtubedl_android.mapper.VideoInfo

private enum class FormatFilter { ALL, VIDEO, AUDIO }

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FormatSheet(
    info: VideoInfo,
    state: DownloadUiState,
    vm: MainViewModel,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val exact = remember(info) { FormatSpec.exactFormats(info) }
    var filter by remember(info) { mutableStateOf(FormatFilter.ALL) }
    val defaultId = remember(exact) {
        exact.firstOrNull {
            it.kind == FormatKind.VIDEO_WITH_AUDIO && it.height in 1..1080 && it.ext == "mp4"
        }?.formatId
            ?: exact.firstOrNull {
                it.kind == FormatKind.VIDEO_WITH_AUDIO && it.height in 1..1080
            }?.formatId
            ?: exact.firstOrNull { it.height in 1..1080 }?.formatId
            ?: exact.firstOrNull()?.formatId
            ?: ""
    }
    var selectedId by remember(info) { mutableStateOf(defaultId) }
    var presetKey by remember(info) { mutableStateOf(DownloadFormat.VIDEO_720.key) }
    val filtered = remember(exact, filter) {
        exact.filter { format ->
            when (filter) {
                FormatFilter.ALL -> true
                FormatFilter.VIDEO -> format.kind != FormatKind.AUDIO_ONLY
                FormatFilter.AUDIO -> format.kind == FormatKind.AUDIO_ONLY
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                RemoteThumbnail(info.thumbnail, Modifier.width(104.dp).height(62.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        info.title ?: info.fulltitle ?: "ویدیو",
                        style = MaterialTheme.typography.titleMedium,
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
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Switch(
                    checked = state.playlist,
                    onCheckedChange = vm::onPlaylistToggle,
                )
                Column {
                    Text("دانلود کل پلی‌لیست", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "اگر لینک پلی‌لیست یا کانال باشد",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            if (exact.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "فرمت دقیق",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        "${faNum(exact.size)} فرمت",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FormatFilter.entries.forEach { option ->
                        FilterChip(
                            selected = filter == option,
                            onClick = { filter = option },
                            label = { Text(formatFilterLabel(option)) },
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(filtered, key = { it.formatId }) { format ->
                        FormatRow(
                            format = format,
                            selected = selectedId == format.formatId,
                            onClick = { selectedId = format.formatId },
                        )
                    }
                    if (filtered.isEmpty()) {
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
                Spacer(Modifier.height(8.dp))
                val chosen = exact.firstOrNull { it.formatId == selectedId } ?: filtered.firstOrNull()
                Button(
                    onClick = {
                        val format = exact.firstOrNull { it.formatId == selectedId }
                            ?: filtered.firstOrNull()
                            ?: return@Button
                        vm.enqueueSelection(
                            DownloadSelection(
                                label = exactFormatLabel(format),
                                formatSelector = format.selector,
                                audioOnly = format.audioOnly,
                                mergeOutputFormat = format.mergeOutputFormat,
                            )
                        )
                    },
                    enabled = chosen != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("افزودن به صف دانلود")
                }
            } else {
                Text("کیفیت / فرمت", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DownloadFormat.entries.forEach { preset ->
                        FilterChip(
                            selected = presetKey == preset.key,
                            onClick = { presetKey = preset.key },
                            label = { Text(formatLabel(preset)) },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = {
                        val preset = DownloadFormat.fromKey(presetKey)
                        vm.enqueueSelection(
                            DownloadSelection(
                                label = formatLabel(preset),
                                presetKey = preset.key,
                            )
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Text("افزودن به صف دانلود")
                }
            }

            Spacer(Modifier.height(6.dp))
            Text(
                "فایل در Downloads/SnapForge ذخیره می‌شود.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.navigationBarsPadding().height(12.dp))
        }
    }
}

@Composable
private fun FormatRow(
    format: ExactFormat,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container = if (selected) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceVariant
    val content = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(
            containerColor = container,
            contentColor = content,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            RadioButton(selected = selected, onClick = onClick)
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
                    )
                    Text(
                        exactFormatKindLabel(format.kind),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) content.copy(alpha = 0.85f)
                        else MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    exactFormatDetail(format),
                    style = MaterialTheme.typography.bodySmall,
                    color = content.copy(alpha = 0.78f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun formatFilterLabel(filter: FormatFilter): String = when (filter) {
    FormatFilter.ALL -> "همه"
    FormatFilter.VIDEO -> "ویدیو"
    FormatFilter.AUDIO -> "صدا"
}
