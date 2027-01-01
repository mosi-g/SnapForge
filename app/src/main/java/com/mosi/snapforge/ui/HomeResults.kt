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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosi.snapforge.engine.SearchResult
import com.mosi.snapforge.engine.SearchTab

@Composable
internal fun ResultsArea(state: DownloadUiState, vm: MainViewModel) {
    val strings = LocalStrings.current
    val isSubs = state.activeTab == SearchTab.SUBS
    val subsLoading = isSubs && state.subscriptionLoading
    when {
        state.fetchingInfo -> LoadingState(strings.checkingLink)
        state.searching || subsLoading -> LoadingState(
            if (subsLoading) strings.loadingChannelVideos else strings.searching
        )

        state.searchResults.isEmpty() -> {
            when {
                state.hasSearched -> EmptyHomeState(
                    icon = AppIcons.Search,
                    title = strings.noResults,
                    hint = strings.noResultsHint,
                )
                isSubs && state.subscriptions.isEmpty() -> EmptyHomeState(
                    icon = AppIcons.Subscriptions,
                    title = strings.subsEmpty,
                    hint = strings.subsEmptyHint,
                )
                isSubs -> EmptyHomeState(
                    icon = AppIcons.VideoLibrary,
                    title = strings.noVideos,
                    hint = strings.noVideosHint,
                )
                else -> EmptyHomeState(
                    icon = AppIcons.Search,
                    title = strings.searchTitle,
                    hint = strings.searchEmptyHint,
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
                        strings.resultsCount(state.searchResults.size),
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
internal fun SearchResultCard(
    result: SearchResult,
    loading: Boolean,
    subscribed: Boolean,
    onOpen: () -> Unit,
    onSubscribe: () -> Unit,
) {
    val strings = LocalStrings.current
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
                            strings.digits(durationLabel(result.durationSeconds)),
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
                            text = if (subscribed) strings.following else strings.subscribe,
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
internal fun LoadingState(message: String) {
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
internal fun EmptyHomeState(icon: ImageVector, title: String, hint: String) {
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
