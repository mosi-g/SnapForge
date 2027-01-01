package com.mosi.snapforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.engine.MoreSite
import com.mosi.snapforge.engine.SearchTab
import kotlin.math.roundToInt

@Composable
internal fun Messages(state: DownloadUiState, vm: MainViewModel) {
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
internal fun ActiveBanners(state: DownloadUiState, onOpenDownloads: () -> Unit) {
    val current = state.currentDownload
    when {
        current != null -> ActiveDownloadBanner(current, state.activeDownloads.size, onOpenDownloads)
        state.activeDownloads.isNotEmpty() -> QueuedBanner(state.activeDownloads.size, onOpenDownloads)
    }
}

@Composable
internal fun ActiveDownloadBanner(item: QueueItem, activeCount: Int, onOpenDownloads: () -> Unit) {
    val strings = LocalStrings.current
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
strings.downloadingBanner(item.formatLabel, if (activeCount > 1) activeCount - 1 else 0),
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
                    strings.percent(item.progress.roundToInt()),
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
internal fun QueuedBanner(count: Int, onOpenDownloads: () -> Unit) {
    val strings = LocalStrings.current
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
                strings.queuedBanner(count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            Text(strings.viewQueue, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
internal fun SearchControls(
    state: DownloadUiState,
    vm: MainViewModel,
    context: android.content.Context,
) {
    val strings = LocalStrings.current
    val hasUrl = extractUrl(state.url) != null
    val hint = when (state.activeTab) {
        SearchTab.SEARCH -> strings.hintLinkOrSearch
        SearchTab.YOUTUBE -> strings.hintSearchYoutube
        SearchTab.MUSIC -> strings.hintSearchYoutubeMusic
        SearchTab.MORE -> strings.searchInSite(moreSiteLabel(strings, state.moreSite))
        SearchTab.SUBS -> strings.hintChannel
    }
    SnapSearchBar(
        value = state.url,
        onValueChange = vm::onUrlChange,
        hint = hint,
        leadingIcon = if (hasUrl) AppIcons.Link else AppIcons.Search,
        actionIcon = if (hasUrl) AppIcons.DownloadArrow else AppIcons.Search,
        actionDescription = if (hasUrl) strings.checkLink else strings.search,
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
                    label = moreSiteLabel(strings, site),
                    selected = state.moreSite == site,
                    onClick = { vm.selectMoreSite(site) },
                )
            }
        }
        Text(
            strings.moreSitesHint,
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
internal fun SubsControls(state: DownloadUiState, vm: MainViewModel) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    SnapSearchBar(
        value = state.url,
        onValueChange = vm::onUrlChange,
        hint = strings.hintChannel,
        leadingIcon = AppIcons.Subscriptions,
        actionIcon = AppIcons.Add,
        actionDescription = strings.addChannel,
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
                    strings.latestVideos(selected.title),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                SnapTextButton(
                    text = strings.removeSubscription,
                    onClick = { vm.removeSubscription(selected.id) },
                )
            }
        }
    }
    if (state.enginePreparing) EnginePreparingRow()
}

