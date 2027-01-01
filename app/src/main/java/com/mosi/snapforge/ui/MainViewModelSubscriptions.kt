package com.mosi.snapforge.ui

import androidx.lifecycle.viewModelScope
import com.mosi.snapforge.data.Subscription
import com.mosi.snapforge.engine.DownloadEngine
import com.mosi.snapforge.engine.SearchEngine
import com.mosi.snapforge.engine.SearchTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

/** Channel subscriptions, split from MainViewModel unchanged. */

internal fun MainViewModel.addSubscription(input: String) {
    val url = SearchEngine.normalizeChannelUrl(input)
    if (url == null) {
        _uiState.update {
            it.copy(error = strings.invalidChannel)
        }
        return
    }
    val existing = _uiState.value.subscriptions.firstOrNull { it.url == url }
    if (existing != null) {
        _uiState.update {
            it.copy(
                selectedSubscriptionId = existing.id,
                url = "",
                error = null,
                statusMessage = strings.channelAlreadyFollowed,
            )
        }
        loadSubscription(existing.id)
        return
    }
    val item = Subscription(
        id = UUID.randomUUID().toString(),
        url = url,
        title = guessChannelTitle(url),
    )
    val list = subscriptionStore.add(item)
    _uiState.update {
        it.copy(
            subscriptions = list,
            selectedSubscriptionId = item.id,
            url = "",
            error = null,
            statusMessage = strings.channelAdded,
        )
    }
    loadSubscription(item.id)
}

internal fun MainViewModel.toggleSubscription(channelUrl: String?, channelName: String?, thumbnail: String?) {
    val url = SearchEngine.normalizeChannelUrl(channelUrl ?: return) ?: return
    val existing = _uiState.value.subscriptions.firstOrNull { it.url == url }
    if (existing != null) {
        removeSubscription(existing.id)
        return
    }
    val item = Subscription(
        id = UUID.randomUUID().toString(),
        url = url,
        title = channelName?.trim()?.takeIf { it.isNotBlank() } ?: guessChannelTitle(url),
        thumbnail = thumbnail,
    )
    val list = subscriptionStore.add(item)
    _uiState.update {
        it.copy(
            subscriptions = list,
            statusMessage = strings.channelAdded,
            error = null,
        )
    }
}

internal fun MainViewModel.removeSubscription(id: String) {
    val list = subscriptionStore.remove(id)
    val state = _uiState.value
    val wasSelected = state.selectedSubscriptionId == id
    val nextSelected = state.selectedSubscriptionId
        ?.takeIf { it != id && list.any { sub -> sub.id == it } }
        ?: list.firstOrNull()?.id
    _uiState.update {
        it.copy(
            subscriptions = list,
            selectedSubscriptionId = nextSelected,
            statusMessage = strings.subscriptionRemoved,
            error = null,
            searchResults = if (wasSelected) emptyList() else it.searchResults,
            searchPageTitle = if (wasSelected) null else it.searchPageTitle,
            hasSearched = if (wasSelected) false else it.hasSearched,
        )
    }
    if (wasSelected && _uiState.value.activeTab == SearchTab.SUBS) {
        if (nextSelected != null) loadSubscription(nextSelected) else subSeq.incrementAndGet()
    }
}

internal fun MainViewModel.selectSubscription(id: String) {
    if (_uiState.value.selectedSubscriptionId == id && _uiState.value.searchResults.isNotEmpty()) return
    _uiState.update { it.copy(selectedSubscriptionId = id) }
    loadSubscription(id)
}

internal fun MainViewModel.ensureSubscriptionLoaded() {
    val state = _uiState.value
    if (state.activeTab != SearchTab.SUBS || state.subscriptionLoading) return
    val selected = state.selectedSubscriptionId
        ?.takeIf { id -> state.subscriptions.any { it.id == id } }
        ?: state.subscriptions.firstOrNull()?.id
    if (selected == null) {
        _uiState.update {
            it.copy(selectedSubscriptionId = null, searchResults = emptyList(), hasSearched = false)
        }
        return
    }
    _uiState.update { it.copy(selectedSubscriptionId = selected) }
    loadSubscription(selected)
}

internal fun MainViewModel.loadSubscription(id: String) {
    val subscription = _uiState.value.subscriptions.firstOrNull { it.id == id } ?: return
    val seq = subSeq.incrementAndGet()
    searchSeq.incrementAndGet()
    viewModelScope.launch(Dispatchers.IO) {
        var cookies: String? = null
        _uiState.update {
            it.copy(
                subscriptionLoading = true,
                searching = false,
                searchResults = emptyList(),
                searchPageTitle = null,
                hasSearched = false,
                error = null,
                statusMessage = null,
            )
        }
        try {
            DownloadEngine.ensureReady(appContext)
            cookies = cookiePath(listOf(subscription.url))
            val page = SearchEngine.channelLatest(
                context = appContext,
                url = subscription.url,
                cookiePath = cookies,
            )
            if (seq != subSeq.get()) return@launch
            val newTitle = page.title?.takeIf { it.isNotBlank() } ?: subscription.title
            val newThumb = page.results.firstOrNull { it.channelUrl == subscription.url }?.thumbnail
                ?: subscription.thumbnail
            val updatedSubs = subscriptionStore.update(id, newTitle, newThumb)
            val version = DownloadEngine.versionName(appContext)
            _uiState.update {
                it.copy(
                    subscriptionLoading = false,
                    subscriptions = updatedSubs,
                    searchResults = page.results,
                    searchPageTitle = newTitle,
                    hasSearched = true,
                    engineReady = true,
                    enginePreparing = false,
                    engineVersion = version,
                )
            }
        } catch (e: Exception) {
            if (seq != subSeq.get()) return@launch
            _uiState.update {
                it.copy(
                    subscriptionLoading = false,
                    hasSearched = true,
                    error = strings.channelVideosFailed(friendly(e)),
                )
            }
        } finally {
            deleteCookieFile(cookies)
        }
    }
}

internal fun MainViewModel.guessChannelTitle(url: String): String {
    val tail = url.substringAfterLast('/').takeIf { it.isNotBlank() && !it.startsWith("channel") }
    return tail ?: url
}

// ---------------------------------------------------------------------
// Format sheet -> queue
// ---------------------------------------------------------------------

