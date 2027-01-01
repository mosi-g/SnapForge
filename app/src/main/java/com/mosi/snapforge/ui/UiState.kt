package com.mosi.snapforge.ui

import com.mosi.snapforge.data.AppLanguage
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.data.QueueStatus
import com.mosi.snapforge.data.Subscription
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.MoreSite
import com.mosi.snapforge.engine.SearchResult
import com.mosi.snapforge.engine.SearchTab
import com.yausername.youtubedl_android.mapper.VideoInfo

data class DownloadUiState(
    val url: String = "",
    val activeTab: SearchTab = SearchTab.SEARCH,
    val moreSite: MoreSite = MoreSite.SOUNDCLOUD,
    val searching: Boolean = false,
    val searchResults: List<SearchResult> = emptyList(),
    val searchPageTitle: String? = null,
    val hasSearched: Boolean = false,
    val loadingResultId: String? = null,
    val info: VideoInfo? = null,
    val infoUrl: String? = null,
    val infoAllowUnplayable: Boolean = false,
    /** Saved probe JSON for --load-info-json reuse at download time. */
    val infoJsonPath: String? = null,
    val fetchingInfo: Boolean = false,
    val playlist: Boolean = false,
    val queue: List<QueueItem> = emptyList(),
    val history: List<HistoryItem> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val selectedSubscriptionId: String? = null,
    val subscriptionLoading: Boolean = false,
    val enginePreparing: Boolean = true,
    val engineReady: Boolean = false,
    val engineVersion: String = "",
    val engineUpdating: Boolean = false,
    val engineMessage: String? = null,
    val statusMessage: String? = null,
    /** Shared/viewed link waiting for the user's confirmation dialog. */
    val pendingSharedLink: String? = null,
    val error: String? = null,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val language: AppLanguage = AppLanguage.FA,
    val rememberChoice: Boolean = true,
    val lastMediaType: String? = null,
    val lastFormatId: String? = null,
    val lastPresetKey: String? = null,
) {
    val activeDownloads: List<QueueItem>
        get() = queue.filter { it.status == QueueStatus.QUEUED || it.status == QueueStatus.DOWNLOADING }
    val failedDownloads: List<QueueItem>
        get() = queue.filter { it.status == QueueStatus.FAILED || it.status == QueueStatus.CANCELED }
    val currentDownload: QueueItem?
        get() = queue.firstOrNull { it.status == QueueStatus.DOWNLOADING }
    val downloading: Boolean
        get() = currentDownload != null
}

