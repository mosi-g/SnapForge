package com.mosi.snapforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.data.QueueStatus
import kotlin.math.roundToInt

private enum class HistoryFilter(val label: String, val kind: HistoryKind?) {
    ALL("همه", null),
    VIDEO("ویدیو", HistoryKind.VIDEO),
    AUDIO("صدا", HistoryKind.AUDIO),
    IMAGE("تصویر", HistoryKind.IMAGE),
    OTHER("فایل", HistoryKind.OTHER),
}

@Composable
fun DownloadsScreen(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    val active = state.activeDownloads
    val failed = state.failedDownloads
    var showSearch by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by remember { mutableStateOf(HistoryFilter.ALL) }
    var confirmClear by remember { mutableStateOf(false) }

    val queryText = query.trim()
    val filteredHistory = state.history.filter { item ->
        val kind = historyKind(item)
        val matchesFilter = filter.kind == null || kind == filter.kind
        val matchesQuery = queryText.isBlank() ||
            item.title.contains(queryText, ignoreCase = true) ||
            item.formatLabel.contains(queryText, ignoreCase = true) ||
            item.path?.contains(queryText, ignoreCase = true) == true
        matchesFilter && matchesQuery
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
    ) {
        state.error?.let {
            Spacer(Modifier.height(8.dp))
            MessageCard(it, isError = true, onDismiss = vm::clearMessages)
        }
        state.statusMessage?.let {
            Spacer(Modifier.height(8.dp))
            MessageCard(it, isError = false, onDismiss = vm::clearMessages)
        }

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (active.isNotEmpty()) {
                item(key = "active-header") {
                    SectionTitle("در حال دانلود (${faNum(active.size)})")
                }
                items(active, key = { "queue-${it.id}" }) { item ->
                    DownloadingRow(item = item, vm = vm, failed = false)
                }
            }
            if (failed.isNotEmpty()) {
                item(key = "failed-header") {
                    SectionTitle("ناموفق (${faNum(failed.size)})")
                }
                items(failed, key = { "failed-${it.id}" }) { item ->
                    DownloadingRow(item = item, vm = vm, failed = true)
                }
            }

            item(key = "downloaded-header") {
                DownloadedHeader(
                    showSearch = showSearch,
                    filter = filter,
                    historyEmpty = state.history.isEmpty(),
                    onToggleSearch = {
                        showSearch = !showSearch
                        if (!showSearch) query = ""
                    },
                    onSelectFilter = { filter = it },
                    onRequestClear = { confirmClear = true },
                )
            }
            if (showSearch) {
                item(key = "history-search") {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 6.dp),
                        singleLine = true,
                        shape = RoundedCornerShape(50),
                        placeholder = { Text("جستجو در دانلودها") },
                        leadingIcon = {
                            Icon(
                                AppIcons.Search,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        AppIcons.Close,
                                        contentDescription = "پاک کردن جستجو",
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        },
                    )
                }
            }

            if (filteredHistory.isEmpty()) {
                item(key = "empty") {
                    when {
                        state.history.isEmpty() && active.isEmpty() && failed.isEmpty() ->
                            EmptyDownloads()
                        state.history.isEmpty() ->
                            SmallEmpty("هنوز فایلی کامل نشده است؛ پس از پایان دانلود این‌جا ظاهر می‌شود.")
                        else ->
                            SmallEmpty("موردی با این جستجو یا فیلتر پیدا نشد.")
                    }
                }
            } else {
                items(filteredHistory, key = { "history-${it.id}" }) { item ->
                    HistoryRow(
                        item = item,
                        onOpen = { openDownloadedFile(context, item.path) },
                        onShare = { shareDownloadedFile(context, item.path) },
                        onDelete = { vm.removeHistory(item.id) },
                    )
                }
            }
        }
    }

    if (confirmClear) {
        ClearHistoryDialog(
            count = state.history.size,
            onConfirm = {
                vm.clearHistory()
                query = ""
                filter = HistoryFilter.ALL
                confirmClear = false
            },
            onDismiss = { confirmClear = false },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp),
    )
}

@Composable
private fun DownloadedHeader(
    showSearch: Boolean,
    filter: HistoryFilter,
    historyEmpty: Boolean,
    onToggleSearch: () -> Unit,
    onSelectFilter: (HistoryFilter) -> Unit,
    onRequestClear: () -> Unit,
) {
    var filterMenu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "دانلودشده‌ها",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f),
        )
        Box {
            IconButton(onClick = { filterMenu = true }) {
                Icon(
                    AppIcons.Filter,
                    contentDescription = "فیلتر",
                    tint = if (filter != HistoryFilter.ALL) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurface,
                )
            }
            DropdownMenu(
                expanded = filterMenu,
                onDismissRequest = { filterMenu = false },
            ) {
                HistoryFilter.entries.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    if (filter == option) AppIcons.CheckCircle else AppIcons.RadioUnchecked,
                                    contentDescription = null,
                                    tint = if (filter == option) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(option.label)
                            }
                        },
                        onClick = {
                            onSelectFilter(option)
                            filterMenu = false
                        },
                    )
                }
            }
        }
        IconButton(onClick = onRequestClear, enabled = !historyEmpty) {
            Icon(
                AppIcons.Delete,
                contentDescription = "پاک کردن تاریخچه",
                tint = if (historyEmpty) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.onSurface,
            )
        }
        IconButton(onClick = onToggleSearch) {
            Icon(
                if (showSearch) AppIcons.Close else AppIcons.Search,
                contentDescription = if (showSearch) "بستن جستجو" else "جستجو",
                tint = if (showSearch) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun DownloadingRow(item: QueueItem, vm: MainViewModel, failed: Boolean) {
    val kind = mediaKind(null, item.formatLabel)
    val percent = faNum(item.progress.roundToInt().coerceIn(0, 100)) + "٪"
    val progress = if (item.status == QueueStatus.DOWNLOADING) {
        (item.progress / 100f).coerceIn(0f, 1f)
    } else {
        0f
    }
    val statusText = when (item.status) {
        QueueStatus.DOWNLOADING -> if (item.etaSeconds > 0) {
            "در حال دانلود • ${faNum(item.etaSeconds)} ثانیه"
        } else {
            "در حال دانلود…"
        }
        QueueStatus.QUEUED -> "در انتظار نوبت"
        QueueStatus.FAILED -> item.message?.takeIf { it.isNotBlank() } ?: "ناموفق"
        QueueStatus.CANCELED -> "لغو شد"
    }
    val statusColor = if (item.status == QueueStatus.FAILED) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        MediaThumb(
            url = item.thumbnail,
            kind = kind,
            modifier = Modifier.size(76.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                item.title.ifBlank { item.url },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(7.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = statusColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    percent,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                when {
                    failed || item.status == QueueStatus.FAILED || item.status == QueueStatus.CANCELED -> {
                        SnapTextButton(
                            text = "تلاش دوباره",
                            onClick = { vm.retryQueueItem(item.id) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        )
                        SnapTextButton(
                            text = "حذف",
                            onClick = { vm.cancelQueueItem(item.id) },
                            contentColor = MaterialTheme.colorScheme.error,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    item.status == QueueStatus.QUEUED -> SnapTextButton(
                        text = "حذف از صف",
                        onClick = { vm.cancelQueueItem(item.id) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    )
                    else -> SnapTextButton(
                        text = "لغو",
                        onClick = { vm.cancelQueueItem(item.id) },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }
        Icon(
            AppIcons.ChevronForward,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
            modifier = Modifier
                .padding(top = 4.dp)
                .size(20.dp)
                .graphicsLayer(scaleX = -1f),
        )
    }
}

@Composable
private fun HistoryRow(
    item: HistoryItem,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val kind = historyKind(item)
    var menuOpen by remember { mutableStateOf(false) }
    val meta = buildString {
        append(historyKindLabel(kind))
        append(" | ")
        append(formatBytes(item.sizeBytes))
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        MediaThumb(
            url = item.thumbnail,
            kind = kind,
            modifier = Modifier.size(82.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(top = 2.dp),
        ) {
            Text(
                item.title.ifBlank { item.url },
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(6.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(
                    iconForKind(kind),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Box {
            IconButton(
                onClick = { menuOpen = true },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    AppIcons.MoreVert,
                    contentDescription = "گزینه‌ها",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            DropdownMenu(
                expanded = menuOpen,
                onDismissRequest = { menuOpen = false },
            ) {
                DropdownMenuItem(
                    text = { Text("باز کردن") },
                    onClick = {
                        menuOpen = false
                        onOpen()
                    },
                )
                DropdownMenuItem(
                    text = { Text("اشتراک‌گذاری") },
                    onClick = {
                        menuOpen = false
                        onShare()
                    },
                )
                DropdownMenuItem(
                    text = {
                        Text("حذف از تاریخچه", color = MaterialTheme.colorScheme.error)
                    },
                    onClick = {
                        menuOpen = false
                        onDelete()
                    },
                )
            }
        }
    }
}

@Composable
private fun MediaThumb(url: String?, kind: HistoryKind, modifier: Modifier = Modifier) {
    var failed by remember(url) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(kindContainer(kind)),
        contentAlignment = Alignment.Center,
    ) {
        if (!url.isNullOrBlank() && !failed) {
            AsyncImage(
                model = url,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                onError = { failed = true },
            )
        } else {
            Icon(
                iconForKind(kind),
                contentDescription = null,
                tint = kindTint(kind),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}

private fun iconForKind(kind: HistoryKind): ImageVector = when (kind) {
    HistoryKind.VIDEO -> AppIcons.Video
    HistoryKind.AUDIO -> AppIcons.Music
    HistoryKind.IMAGE -> AppIcons.Image
    HistoryKind.OTHER -> AppIcons.Folder
}

private fun kindContainer(kind: HistoryKind): Color = when (kind) {
    HistoryKind.VIDEO -> Color(0xFF3D060D)
    HistoryKind.AUDIO -> Color(0xFF2E1F05)
    HistoryKind.IMAGE -> Color(0xFF331A05)
    HistoryKind.OTHER -> Color(0xFF241012)
}

private fun kindTint(kind: HistoryKind): Color = when (kind) {
    HistoryKind.VIDEO -> Color(0xFFFF5A4D)
    HistoryKind.AUDIO -> Color(0xFFFFC53D)
    HistoryKind.IMAGE -> Color(0xFFFF7A1A)
    HistoryKind.OTHER -> Color(0xFFC9A79B)
}

@Composable
private fun EmptyDownloads() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 64.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(70.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                AppIcons.VideoLibrary,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text("هنوز دانلودی نداری", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "از تب دانلود یک لینک را بررسی کن، فرمت دقیق را انتخاب کن و به صف اضافه کن.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SmallEmpty(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 20.dp),
    )
}

@Composable
private fun ClearHistoryDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پاک کردن تاریخچه") },
        text = {
            Text(
                "همه ${faNum(count)} مورد از تاریخچه دانلود پاک شود؟ " +
                    "فایل‌های ذخیره‌شده روی حافظه حذف نمی‌شوند."
            )
        },
        confirmButton = {
            SnapTextButton(
                text = "پاک کردن",
                onClick = onConfirm,
                contentColor = MaterialTheme.colorScheme.error,
            )
        },
        dismissButton = {
            SnapTextButton(text = "انصراف", onClick = onDismiss)
        },
    )
}
