package com.mosi.snapforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.engine.MoreSite
import com.mosi.snapforge.engine.SearchResult
import com.mosi.snapforge.engine.SearchTab
import kotlin.math.roundToInt

@Composable
fun HomeScreen(
    state: DownloadUiState,
    vm: MainViewModel,
    onOpenDownloads: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
    ) {
        Text(
            "SnapForge",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.ExtraBold,
        )
        Text(
            "جستجو، بررسی لینک و دانلود ویدیو و صدا",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchTab.entries.forEach { tab ->
                FilterChip(
                    selected = state.activeTab == tab,
                    onClick = { vm.selectHomeTab(tab) },
                    label = { Text(searchTabLabel(tab)) },
                )
            }
        }

        val currentDownload = state.currentDownload
        if (currentDownload != null) {
            ActiveDownloadBanner(currentDownload, state.activeDownloads.size, onOpenDownloads)
        } else if (state.activeDownloads.isNotEmpty()) {
            QueuedBanner(state.activeDownloads.size, onOpenDownloads)
        }

        Spacer(Modifier.height(10.dp))

        if (state.activeTab == SearchTab.SUBS) {
            SubsControls(state, vm)
        } else {
            SearchControls(state, vm, context)
        }

        state.error?.let {
            Spacer(Modifier.height(8.dp))
            MessageCard(it, isError = true, onDismiss = vm::clearMessages)
        }
        state.statusMessage?.let {
            Spacer(Modifier.height(8.dp))
            MessageCard(it, isError = false, onDismiss = vm::clearMessages)
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(top = 10.dp),
        ) {
            val subsLoading = state.activeTab == SearchTab.SUBS && state.subscriptionLoading
            when {
                state.searching || subsLoading -> LoadingState(
                    if (state.activeTab == SearchTab.SUBS) "در حال دریافت ویدیوهای کانال…"
                    else "در حال جستجو…"
                )

                state.activeTab == SearchTab.SUBS && state.subscriptions.isEmpty() ->
                    EmptyHomeState(
                        icon = "📺",
                        title = "اشتراک‌ها خالی است",
                        hint = "لینک کانال یا @نام را بالا اضافه کن تا آخرین ویدیوهایش این‌جا نمایش داده شود.",
                    )

                state.searchResults.isEmpty() -> {
                    if (state.hasSearched) {
                        EmptyHomeState(
                            icon = "🔎",
                            title = "نتیجه‌ای پیدا نشد",
                            hint = "عبارت دیگری را امتحان کن یا لینک مستقیم را بچسبان.",
                        )
                    } else {
                        when (state.activeTab) {
                            SearchTab.SEARCH -> EmptyHomeState(
                                icon = "⬇️",
                                title = "چیزی برای دانلود پیدا کن",
                                hint = "لینک ویدیو را بچسبان یا یک عبارت جستجو کن؛ بعد فرمت دقیق را انتخاب کن.",
                            )
                            SearchTab.SUBS -> EmptyHomeState(
                                icon = "📺",
                                title = "ویدیویی برای نمایش نیست",
                                hint = "کانال دیگری را انتخاب کن یا یک اشتراک جدید اضافه کن.",
                            )
                            else -> EmptyHomeState(
                                icon = "🔍",
                                title = "جستجو کن",
                                hint = "عبارت مورد نظر را وارد کن و دکمه جستجو را بزن.",
                            )
                        }
                    }
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                "${faNum(state.searchResults.size)} نتیجه",
                                style = MaterialTheme.typography.titleSmall,
                                modifier = Modifier.weight(1f),
                            )
                            state.searchPageTitle?.takeIf { it.isNotBlank() }?.let { title ->
                                Text(
                                    title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.widthIn(max = 190.dp),
                                )
                            }
                        }
                    }
                    items(state.searchResults, key = { it.url }) { result ->
                        val subscribed = result.channelUrl != null &&
                            state.subscriptions.any { it.url == result.channelUrl }
                        SearchResultCard(
                            result = result,
                            loading = state.loadingResultId == result.id,
                            subscribed = subscribed,
                            onOpen = { vm.openResult(result) },
                            onSubscribe = {
                                vm.toggleSubscription(
                                    result.channelUrl,
                                    result.channelName ?: result.uploader,
                                    result.thumbnail,
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActiveDownloadBanner(item: QueueItem, activeCount: Int, onOpenDownloads: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clickable(onClick = onOpenDownloads),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                RemoteThumbnail(item.thumbnail, Modifier.width(60.dp).height(40.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "در حال دانلود • ${item.formatLabel}" +
                            if (activeCount > 1) " • ${faNum(activeCount - 1)} در صف" else "",
                        style = MaterialTheme.typography.labelSmall,
                    )
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    faNum(item.progress.roundToInt()) + "٪",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            LinearProgressIndicator(
                progress = { item.progress / 100f },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun QueuedBanner(count: Int, onOpenDownloads: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .clickable(onClick = onOpenDownloads),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "در صف دانلود: ${faNum(count)} مورد",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text("مشاهده صف ←", style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SearchControls(
    state: DownloadUiState,
    vm: MainViewModel,
    context: android.content.Context,
) {
    val hasUrl = extractUrl(state.url) != null
    OutlinedTextField(
        value = state.url,
        onValueChange = vm::onUrlChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(inputLabel(state)) },
        leadingIcon = { Text(if (hasUrl) "🔗" else "🔍", fontSize = 18.sp) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
    )

    if (state.activeTab == SearchTab.MORE) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            MoreSite.entries.forEach { site ->
                FilterChip(
                    selected = state.moreSite == site,
                    onClick = { vm.selectMoreSite(site) },
                    label = { Text(moreSiteLabel(site)) },
                )
            }
        }
        Text(
            "سایت‌های دیگر مثل اینستاگرام، تیک‌تاک، فیسبوک، ایکس، وی‌اوامئو و ردیت: لینک را بچسبان یا از برنامه‌ها اشتراک بده.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }

    Spacer(Modifier.height(8.dp))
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
            onClick = vm::submitHomeInput,
            enabled = state.url.isNotBlank() && !state.fetchingInfo && !state.searching,
            shape = RoundedCornerShape(50),
        ) {
            if (state.fetchingInfo) {
                InlineSpinner()
                Spacer(Modifier.width(8.dp))
                Text("بررسی لینک…")
            } else if (state.searching) {
                InlineSpinner()
                Spacer(Modifier.width(8.dp))
                Text("در حال جستجو…")
            } else {
                Text(if (hasUrl) "بررسی لینک" else "جستجو")
            }
        }
    }

    if (state.enginePreparing) {
        Row(
            modifier = Modifier.padding(top = 8.dp),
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
}

@Composable
private fun SubsControls(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    OutlinedTextField(
        value = state.url,
        onValueChange = vm::onUrlChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text("لینک کانال یا @نام") },
        leadingIcon = { Text("📺", fontSize = 18.sp) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
    )
    Spacer(Modifier.height(8.dp))
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FilledTonalButton(
            onClick = {
                val text = readClipboard(context)
                if (text != null) vm.onUrlChange(extractUrl(text) ?: text.trim())
            },
            shape = RoundedCornerShape(50),
        ) {
            Text("چسباندن")
        }
        Button(
            onClick = { vm.addSubscription(state.url) },
            enabled = state.url.isNotBlank() && !state.subscriptionLoading,
            shape = RoundedCornerShape(50),
        ) {
            Text("افزودن کانال")
        }
    }
    if (state.subscriptions.isNotEmpty()) {
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.subscriptions.forEach { sub ->
                FilterChip(
                    selected = state.selectedSubscriptionId == sub.id,
                    onClick = { vm.selectSubscription(sub.id) },
                    label = {
                        Text(
                            sub.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 160.dp),
                        )
                    },
                )
            }
        }
        val selected = state.subscriptions.firstOrNull { it.id == state.selectedSubscriptionId }
        if (selected != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "آخرین ویدیوهای ${selected.title}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { vm.removeSubscription(selected.id) }) {
                    Text("حذف اشتراک")
                }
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
}

@Composable
private fun SearchResultCard(
    result: SearchResult,
    loading: Boolean,
    subscribed: Boolean,
    onOpen: () -> Unit,
    onSubscribe: () -> Unit,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !loading, onClick = onOpen),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(contentAlignment = Alignment.Center) {
                RemoteThumbnail(result.thumbnail, Modifier.width(118.dp).height(68.dp))
                if (loading) {
                    CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    result.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                result.uploader?.takeIf { it.isNotBlank() }?.let { uploader ->
                    Text(
                        uploader,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (result.durationSeconds > 0) {
                        Text(
                            faDigits(durationLabel(result.durationSeconds)),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    if (result.channelUrl != null) {
                        TextButton(
                            onClick = onSubscribe,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        ) {
                            Text(
                                if (subscribed) "دنبال می‌شود" else "＋ اشتراک",
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InlineSpinner() {
    CircularProgressIndicator(
        modifier = Modifier.size(16.dp),
        strokeWidth = 2.dp,
        color = MaterialTheme.colorScheme.onPrimary,
    )
}

@Composable
private fun LoadingState(message: String) {
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(modifier = Modifier.size(34.dp), strokeWidth = 3.dp)
        Spacer(Modifier.height(12.dp))
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyHomeState(icon: String, title: String, hint: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(icon, fontSize = 44.sp)
        Spacer(Modifier.height(10.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(4.dp))
        Text(
            hint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun inputLabel(state: DownloadUiState): String = when (state.activeTab) {
    SearchTab.SEARCH -> "لینک ویدیو یا عبارت جستجو"
    SearchTab.YOUTUBE -> "جستجو در یوتیوب"
    SearchTab.MUSIC -> "جستجو در یوتیوب موزیک"
    SearchTab.MORE -> "جستجو در ${moreSiteLabel(state.moreSite)}"
    SearchTab.SUBS -> "لینک کانال یا @نام"
}
