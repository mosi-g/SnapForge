package com.mosi.snapforge.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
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
    onOpenBrowser: () -> Unit,
) {
    val context = LocalContext.current
    val isSubs = state.activeTab == SearchTab.SUBS
    val showHero = state.activeTab == SearchTab.SEARCH &&
        !state.hasSearched &&
        state.searchResults.isEmpty() &&
        !state.searching &&
        !state.fetchingInfo &&
        state.loadingResultId == null

    Column(modifier = Modifier.fillMaxSize()) {
        HomeHeader(onOpenBrowser = onOpenBrowser)
        HomeTabRow(active = state.activeTab, onSelect = vm::selectHomeTab)

        if (showHero) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                HeroWallpaper(
                    Modifier
                        .fillMaxWidth()
                        .height(390.dp)
                        .align(Alignment.TopCenter),
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Spacer(Modifier.height(70.dp))
                    Text(
                        text = "SnapForge",
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontSize = 40.sp,
                            lineHeight = 48.sp,
                            fontWeight = FontWeight.ExtraBold,
                        ),
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(22.dp))
                    SnapSearchBar(
                        value = state.url,
                        onValueChange = vm::onUrlChange,
                        hint = "جستجو برای دانلود",
                        leadingIcon = if (extractUrl(state.url) != null) AppIcons.Link
                        else AppIcons.DownloadTray,
                        actionIcon = AppIcons.Search,
                        actionDescription = "جستجو",
                        actionEnabled = state.url.isNotBlank(),
                        loading = state.fetchingInfo || state.searching,
                        onAction = vm::submitHomeInput,
                    )
                    Spacer(Modifier.height(6.dp))
                    PasteChip {
                        readClipboard(context)?.let { text ->
                            vm.onUrlChange(extractUrl(text) ?: text.trim())
                        }
                    }
                    BrowserCtaCard(onOpenBrowser)
                    if (state.enginePreparing) EnginePreparingRow()
                    Messages(state, vm)
                    ActiveBanners(state, onOpenDownloads)
                    Spacer(Modifier.height(24.dp))
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(top = 6.dp),
            ) {
                if (isSubs) {
                    SubsControls(state, vm)
                } else {
                    SearchControls(state, vm, context)
                }
                Messages(state, vm)
                ActiveBanners(state, onOpenDownloads)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                ) {
                    ResultsArea(state, vm)
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(onOpenBrowser: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 18.dp, end = 14.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                "SnapForge",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.ExtraBold,
            )
            Text(
                "جستجو، مرور و دانلود",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Surface(
            onClick = onOpenBrowser,
            shape = RoundedCornerShape(50),
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    AppIcons.Globe,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    "مرورگر",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun HomeTabRow(active: SearchTab, onSelect: (SearchTab) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchTab.entries.forEach { tab ->
            val selected = active == tab
            Surface(
                onClick = { onSelect(tab) },
                shape = RoundedCornerShape(50),
                color = if (selected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
            ) {
                Text(
                    text = searchTabLabel(tab),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.ExtraBold else FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun BrowserCtaCard(onOpenBrowser: () -> Unit) {
    Surface(
        onClick = onOpenBrowser,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 10.dp, bottomEnd = 24.dp, bottomStart = 10.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    AppIcons.Globe,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "مرورگر داخلی",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "مرور وب، ورود به حساب و دانلود از صفحه",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                AppIcons.ChevronForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.65f),
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer(scaleX = -1f),
            )
        }
    }
}

@Composable
private fun HeroWallpaper(modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    Box(
        modifier = modifier.clip(
            RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)
        ),
    ) {
        WallTile(
            AppIcons.Video, Color(0xFF3D060D), Color(0xFFFF5A4D),
            Modifier.align(Alignment.TopStart).offset(x = 18.dp, y = 6.dp).size(78.dp), -12f,
        )
        WallTile(
            AppIcons.Music, Color(0xFF2E1F05), Color(0xFFFFC53D),
            Modifier.align(Alignment.TopCenter).offset(x = (-36).dp, y = 20.dp).size(84.dp), 8f,
        )
        WallTile(
            AppIcons.Share, Color(0xFF331A05), Color(0xFFFF7A1A),
            Modifier.align(Alignment.TopEnd).offset(x = (-16).dp, y = 2.dp).size(76.dp), -8f,
        )
        WallTile(
            AppIcons.Image, Color(0xFF2A0A12), Color(0xFFFF8FA3),
            Modifier.align(Alignment.TopStart).offset(x = 96.dp, y = 86.dp).size(88.dp), 10f,
        )
        WallTile(
            AppIcons.PlayArrow, Color(0xFF3A2405), Color(0xFFFFD166),
            Modifier.align(Alignment.TopCenter).offset(x = 44.dp, y = 96.dp).size(80.dp), -6f,
        )
        WallTile(
            AppIcons.Chat, Color(0xFF241012), Color(0xFFFF9E6B),
            Modifier.align(Alignment.TopEnd).offset(x = (-92).dp, y = 92.dp).size(84.dp), 12f,
        )
        WallTile(
            AppIcons.DownloadArrow, Color(0xFF3D0E06), Color(0xFFFF6B35),
            Modifier.align(Alignment.TopStart).offset(x = 26.dp, y = 174.dp).size(82.dp), 8f,
        )
        WallTile(
            AppIcons.Globe, Color(0xFF1F0D10), Color(0xFFFFC53D),
            Modifier.align(Alignment.TopEnd).offset(x = (-28).dp, y = 178.dp).size(78.dp), -10f,
        )
        WallTile(
            AppIcons.Lock, Color(0xFF2E1F05), Color(0xFFFFB703),
            Modifier.align(Alignment.TopCenter).offset(x = (-86).dp, y = 184.dp).size(74.dp), 6f,
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to background.copy(alpha = 0.10f),
                        0.30f to background.copy(alpha = 0.35f),
                        0.72f to background.copy(alpha = 0.94f),
                        1f to background,
                    )
                ),
        )
    }
}

@Composable
private fun WallTile(
    icon: ImageVector,
    container: Color,
    tint: Color,
    modifier: Modifier,
    rotation: Float,
) {
    Box(
        modifier = modifier
            .graphicsLayer(rotationZ = rotation, alpha = 0.55f)
            .clip(RoundedCornerShape(topStart = 20.dp, topEnd = 8.dp, bottomEnd = 20.dp, bottomStart = 8.dp))
            .background(container),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(36.dp),
        )
    }
}

@Composable
private fun SnapSearchBar(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    leadingIcon: ImageVector,
    actionIcon: ImageVector,
    actionDescription: String,
    actionEnabled: Boolean,
    loading: Boolean,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp),
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        tonalElevation = 0.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                leadingIcon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(modifier = Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        text = hint,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface,
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(
                        onSearch = { if (actionEnabled && !loading) onAction() },
                    ),
                )
            }
            Spacer(Modifier.width(6.dp))
            val active = actionEnabled || loading
            Surface(
                onClick = onAction,
                enabled = actionEnabled && !loading,
                shape = CircleShape,
                color = if (active) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.surfaceVariant,
                contentColor = if (active) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(42.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (loading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Icon(
                            actionIcon,
                            contentDescription = actionDescription,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PasteChip(onPaste: () -> Unit) {
    SnapTextButton(
        text = "چسباندن از کلیپ‌بورد",
        onClick = onPaste,
        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
    )
}

@Composable
private fun EnginePreparingRow() {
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

@Composable
private fun Messages(state: DownloadUiState, vm: MainViewModel) {
    state.error?.let {
        Spacer(Modifier.height(8.dp))
        MessageCard(it, isError = true, onDismiss = vm::clearMessages)
    }
    state.statusMessage?.let {
        Spacer(Modifier.height(8.dp))
        MessageCard(it, isError = false, onDismiss = vm::clearMessages)
    }
}

@Composable
private fun ActiveBanners(state: DownloadUiState, onOpenDownloads: () -> Unit) {
    val current = state.currentDownload
    when {
        current != null -> ActiveDownloadBanner(current, state.activeDownloads.size, onOpenDownloads)
        state.activeDownloads.isNotEmpty() -> QueuedBanner(state.activeDownloads.size, onOpenDownloads)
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
    val hint = when (state.activeTab) {
        SearchTab.SEARCH -> "لینک ویدیو یا عبارت جستجو"
        SearchTab.YOUTUBE -> "جستجو در یوتیوب"
        SearchTab.MUSIC -> "جستجو در یوتیوب موزیک"
        SearchTab.MORE -> "جستجو در ${moreSiteLabel(state.moreSite)}"
        SearchTab.SUBS -> "لینک کانال یا @نام"
    }
    SnapSearchBar(
        value = state.url,
        onValueChange = vm::onUrlChange,
        hint = hint,
        leadingIcon = if (hasUrl) AppIcons.Link else AppIcons.Search,
        actionIcon = if (hasUrl) AppIcons.DownloadArrow else AppIcons.Search,
        actionDescription = if (hasUrl) "بررسی لینک" else "جستجو",
        actionEnabled = state.url.isNotBlank() && !state.fetchingInfo && !state.searching,
        loading = state.fetchingInfo || state.searching,
        onAction = vm::submitHomeInput,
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
                SnapChip(
                    label = moreSiteLabel(site),
                    selected = state.moreSite == site,
                    onClick = { vm.selectMoreSite(site) },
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
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        PasteChip {
            readClipboard(context)?.let { text ->
                vm.onUrlChange(extractUrl(text) ?: text.trim())
            }
        }
    }
}

@Composable
private fun SubsControls(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    SnapSearchBar(
        value = state.url,
        onValueChange = vm::onUrlChange,
        hint = "لینک کانال یا @نام",
        leadingIcon = AppIcons.Subscriptions,
        actionIcon = AppIcons.Add,
        actionDescription = "افزودن کانال",
        actionEnabled = state.url.isNotBlank() && !state.subscriptionLoading,
        loading = state.subscriptionLoading,
        onAction = { vm.addSubscription(state.url) },
    )
    Spacer(Modifier.height(4.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        PasteChip {
            readClipboard(context)?.let { text ->
                vm.onUrlChange(extractUrl(text) ?: text.trim())
            }
        }
    }
    if (state.subscriptions.isNotEmpty()) {
        Spacer(Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            state.subscriptions.forEach { sub ->
                SnapChip(
                    label = sub.title,
                    selected = state.selectedSubscriptionId == sub.id,
                    onClick = { vm.selectSubscription(sub.id) },
                    modifier = Modifier.widthIn(max = 190.dp),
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
                SnapTextButton(
                    text = "حذف اشتراک",
                    onClick = { vm.removeSubscription(selected.id) },
                )
            }
        }
    }
    if (state.enginePreparing) EnginePreparingRow()
}

@Composable
private fun ResultsArea(state: DownloadUiState, vm: MainViewModel) {
    val isSubs = state.activeTab == SearchTab.SUBS
    val subsLoading = isSubs && state.subscriptionLoading
    when {
        state.fetchingInfo -> LoadingState("در حال بررسی لینک…")
        state.searching || subsLoading -> LoadingState(
            if (subsLoading) "در حال دریافت ویدیوهای کانال…" else "در حال جستجو…"
        )

        state.searchResults.isEmpty() -> {
            when {
                state.hasSearched -> EmptyHomeState(
                    icon = AppIcons.Search,
                    title = "نتیجه‌ای پیدا نشد",
                    hint = "عبارت دیگری را امتحان کن یا لینک مستقیم را بچسبان.",
                )
                isSubs && state.subscriptions.isEmpty() -> EmptyHomeState(
                    icon = AppIcons.Subscriptions,
                    title = "اشتراک‌ها خالی است",
                    hint = "لینک کانال یا @نام را بالا اضافه کن تا آخرین ویدیوهایش این‌جا نمایش داده شود.",
                )
                isSubs -> EmptyHomeState(
                    icon = AppIcons.VideoLibrary,
                    title = "ویدیویی برای نمایش نیست",
                    hint = "کانال دیگری را انتخاب کن یا یک اشتراک جدید اضافه کن.",
                )
                else -> EmptyHomeState(
                    icon = AppIcons.Search,
                    title = "جستجو کن",
                    hint = "عبارت مورد نظر را وارد کن و دکمه جستجو را بزن.",
                )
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
            Box {
                RemoteThumbnail(result.thumbnail, Modifier.width(124.dp).height(70.dp))
                if (result.durationSeconds > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(5.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.Black.copy(alpha = 0.72f))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            faDigits(durationLabel(result.durationSeconds)),
                            color = Color.White,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
                if (loading) {
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.Black.copy(alpha = 0.35f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(26.dp),
                            strokeWidth = 3.dp,
                            color = Color.White,
                        )
                    }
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
                if (result.channelUrl != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        SnapTextButton(
                            text = if (subscribed) "دنبال می‌شود" else "＋ اشتراک",
                            onClick = onSubscribe,
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        )
                    }
                }
            }
        }
    }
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
private fun EmptyHomeState(icon: ImageVector, title: String, hint: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(Modifier.height(12.dp))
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
