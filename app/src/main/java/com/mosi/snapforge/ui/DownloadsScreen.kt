package com.mosi.snapforge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.data.QueueStatus
import kotlin.math.roundToInt

@Composable
fun DownloadsScreen(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    val active = state.activeDownloads
    val failed = state.failedDownloads
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
    ) {
        Text("دانلودها", style = MaterialTheme.typography.headlineMedium)
        state.error?.let {
            Spacer(Modifier.height(6.dp))
            MessageCard(it, isError = true, onDismiss = vm::clearMessages)
        }
        state.statusMessage?.let {
            Spacer(Modifier.height(6.dp))
            MessageCard(it, isError = false, onDismiss = vm::clearMessages)
        }
        Spacer(Modifier.height(6.dp))
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (active.isNotEmpty()) {
                item(key = "active-header") {
                    SectionHeader("در حال دانلود و صف", "${faNum(active.size)} مورد")
                }
                items(active, key = { "queue-${it.id}" }) { item ->
                    QueueCard(item, vm)
                }
            }
            if (failed.isNotEmpty()) {
                item(key = "failed-header") {
                    SectionHeader("ناموفق", "${faNum(failed.size)} مورد")
                }
                items(failed, key = { "failed-${it.id}" }) { item ->
                    QueueCard(item, vm)
                }
            }
            item(key = "history-header") {
                SectionHeader(
                    "دانلودشده‌ها",
                    if (state.history.isEmpty()) "خالی" else "${faNum(state.history.size)} فایل",
                )
            }
            when {
                state.history.isEmpty() && active.isEmpty() && failed.isEmpty() -> item(key = "empty") {
                    EmptyDownloads()
                }
                state.history.isEmpty() -> item(key = "history-empty") {
                    Text(
                        "هنوز فایلی کامل نشده است. صف را تماشا کن؛ پس از پایان، فایل این‌جا ظاهر می‌شود.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                else -> {
                    items(state.history, key = { "history-${it.id}" }) { item ->
                        HistoryCard(
                            item = item,
                            onOpen = { openDownloadedFile(context, item.path) },
                            onDelete = { vm.removeHistory(item.id) },
                        )
                    }
                    item(key = "clear-history") {
                        OutlinedButton(
                            onClick = vm::clearHistory,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                        ) {
                            Text("پاک کردن تاریخچه")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, trailing: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(
            trailing,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun QueueCard(item: QueueItem, vm: MainViewModel) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RemoteThumbnail(item.thumbnail, Modifier.width(74.dp).height(47.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        item.title.ifBlank { item.url },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        item.formatLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                when (item.status) {
                    QueueStatus.QUEUED -> Text(
                        "در انتظار",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    QueueStatus.DOWNLOADING -> Text(
                        faNum(item.progress.roundToInt()) + "٪",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    QueueStatus.FAILED, QueueStatus.CANCELED -> Text(
                        "ناموفق",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }

            when (item.status) {
                QueueStatus.DOWNLOADING -> {
                    LinearProgressIndicator(
                        progress = { item.progress / 100f },
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            if (item.etaSeconds > 0) {
                                "زمان باقی‌مانده: ${faNum(item.etaSeconds)} ثانیه"
                            } else {
                                "در حال دانلود…"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { vm.cancelQueueItem(item.id) }) {
                            Text("لغو")
                        }
                    }
                }
                QueueStatus.QUEUED -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { vm.cancelQueueItem(item.id) }) {
                            Text("حذف از صف")
                        }
                    }
                }
                QueueStatus.FAILED, QueueStatus.CANCELED -> {
                    item.message?.takeIf { it.isNotBlank() }?.let { message ->
                        Text(
                            message,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { vm.retryQueueItem(item.id) }) {
                            Text("تلاش دوباره")
                        }
                        TextButton(onClick = { vm.cancelQueueItem(item.id) }) {
                            Text("حذف")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryCard(
    item: HistoryItem,
    onOpen: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RemoteThumbnail(item.thumbnail, Modifier.width(98.dp).height(58.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        item.title.ifBlank { item.url },
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            historyFormatLabel(item.formatLabel),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text(
                            formatDate(item.timestamp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item.path?.let { path ->
                Text(
                    path,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (item.path != null) {
                    TextButton(onClick = onOpen) { Text("باز کردن") }
                }
                TextButton(onClick = onDelete) { Text("حذف") }
            }
        }
    }
}

@Composable
private fun EmptyDownloads() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("📥", fontSize = 44.sp)
        Spacer(Modifier.height(10.dp))
        Text("هنوز دانلودی نداری", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(
            "از تب جستجو یک لینک را بررسی کن، فرمت دقیق را انتخاب کن و به صف اضافه کن.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}
