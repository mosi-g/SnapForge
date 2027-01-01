package com.mosi.snapforge.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.HistoryStore
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.data.QueueStatus
import com.mosi.snapforge.data.QueueStore
import com.mosi.snapforge.data.Subscription
import com.mosi.snapforge.data.SubscriptionStore
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.CookieStore
import com.mosi.snapforge.engine.DownloadEngine
import com.mosi.snapforge.engine.DownloadSelection
import com.mosi.snapforge.engine.FormatSpec
import com.mosi.snapforge.engine.MoreSite
import com.mosi.snapforge.engine.SearchEngine
import com.mosi.snapforge.engine.SearchResult
import com.mosi.snapforge.engine.SearchTab
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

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
    val error: String? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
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

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext = app.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val historyStore = HistoryStore(appContext)
    private val queueStore = QueueStore(appContext)
    private val subscriptionStore = SubscriptionStore(appContext)
    private val queueSignal = Channel<Unit>(Channel.CONFLATED)
    private val queueLock = Any()
    private val canceledIds = ConcurrentHashMap.newKeySet<String>()
    private val searchSeq = AtomicInteger(0)
    private val subSeq = AtomicInteger(0)

    /** Last page visited in the built-in browser, restored when it reopens. */
    var lastBrowserUrl: String? = null
        private set

    private val initialQueue: List<QueueItem> = queueStore.load().map { item ->
        if (item.status == QueueStatus.DOWNLOADING) {
            item.copy(status = QueueStatus.QUEUED, progress = 0f, etaSeconds = -1L)
        } else {
            item
        }
    }

    private val _uiState = MutableStateFlow(
        DownloadUiState(
            history = historyStore.load(),
            queue = initialQueue,
            subscriptions = subscriptionStore.load(),
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME, null)),
            rememberChoice = prefs.getBoolean(KEY_REMEMBER_CHOICE, true),
            lastMediaType = prefs.getString(KEY_LAST_MEDIA_TYPE, null),
            lastFormatId = prefs.getString(KEY_LAST_FORMAT_ID, null),
            lastPresetKey = prefs.getString(KEY_LAST_PRESET_KEY, null),
        )
    )
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    init {
        queueStore.save(initialQueue)
        prepareEngine()
        viewModelScope.launch(Dispatchers.IO) {
            for (ignored in queueSignal) {
                while (true) {
                    val next = _uiState.value.queue.firstOrNull { it.status == QueueStatus.QUEUED }
                        ?: break
                    processQueueItem(next)
                }
            }
        }
        queueSignal.trySend(Unit)
    }

    private fun prepareEngine() {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching { DownloadEngine.ensureReady(appContext) }
                .onSuccess {
                    val version = DownloadEngine.versionName(appContext)
                    _uiState.update {
                        it.copy(
                            enginePreparing = false,
                            engineReady = true,
                            engineVersion = version,
                        )
                    }
                }
                .onFailure { e ->
                    _uiState.update {
                        it.copy(
                            enginePreparing = false,
                            error = "آماده‌سازی موتور دانلود ناموفق بود: ${friendly(e)}",
                        )
                    }
                }
        }
    }

    // ---------------------------------------------------------------------
    // Home search / link preview
    // ---------------------------------------------------------------------

    fun onUrlChange(value: String) {
        _uiState.update { it.copy(url = value, error = null, statusMessage = null) }
    }

    // ---------------------------------------------------------------------
    // Built-in browser / authenticated sessions
    // ---------------------------------------------------------------------

    fun rememberBrowserUrl(url: String) {
        if (url.startsWith("http://") || url.startsWith("https://")) {
            lastBrowserUrl = url
        }
    }

    /** Closes the browser, loads the page's URL into SnapForge and previews it. */
    fun onBrowserUrl(rawUrl: String) {
        val url = extractUrl(rawUrl) ?: return
        lastBrowserUrl = url
        searchSeq.incrementAndGet()
        subSeq.incrementAndGet()
        _uiState.update {
            it.copy(
                url = url,
                activeTab = SearchTab.SEARCH,
                searchResults = emptyList(),
                searchPageTitle = null,
                hasSearched = false,
                searching = false,
                loadingResultId = null,
                subscriptionLoading = false,
                error = null,
                statusMessage = null,
            )
        }
        fetchInfo(url, resultId = null)
    }

    /**
     * Exports WebView cookies to a private file for yt-dlp. The browser's
     * current page is included so logins on sites outside the default list
     * are handed over as well.
     */
    private fun cookiePath(extraUrls: List<String?> = emptyList()): String? {
        val extras = buildList {
            lastBrowserUrl?.let { add(it) }
            extraUrls.forEach { if (!it.isNullOrBlank()) add(it) }
        }
        return runCatching {
            CookieStore.export(appContext, extras)?.absolutePath
        }.getOrNull()
    }

    fun onSharedLink(raw: String) {
        val url = extractUrl(raw) ?: return
        searchSeq.incrementAndGet()
        _uiState.update {
            it.copy(
                url = url,
                activeTab = SearchTab.SEARCH,
                searchResults = emptyList(),
                searchPageTitle = null,
                hasSearched = false,
                searching = false,
                subscriptionLoading = false,
                error = null,
                statusMessage = null,
            )
        }
        fetchInfo(url, resultId = null)
    }

    fun selectHomeTab(tab: SearchTab) {
        searchSeq.incrementAndGet()
        subSeq.incrementAndGet()
        _uiState.update {
            it.copy(
                activeTab = tab,
                searchResults = emptyList(),
                searchPageTitle = null,
                hasSearched = false,
                searching = false,
                subscriptionLoading = false,
                loadingResultId = null,
                error = null,
                statusMessage = null,
            )
        }
        if (tab == SearchTab.SUBS) ensureSubscriptionLoaded()
    }

    fun selectMoreSite(site: MoreSite) {
        searchSeq.incrementAndGet()
        _uiState.update {
            it.copy(
                moreSite = site,
                searchResults = emptyList(),
                searchPageTitle = null,
                hasSearched = false,
                searching = false,
                error = null,
            )
        }
    }

    fun submitHomeInput() {
        val snapshot = _uiState.value
        if (snapshot.activeTab == SearchTab.SUBS) return
        val raw = snapshot.url.trim()
        if (raw.isBlank()) {
            _uiState.update {
                it.copy(
                    error = if (snapshot.activeTab == SearchTab.SEARCH) {
                        "یک لینک یا عبارت برای جستجو وارد کن."
                    } else {
                        "عبارت جستجو را وارد کن."
                    }
                )
            }
            return
        }
        val url = extractUrl(raw)
        if (url != null) {
            fetchInfo(url, resultId = null)
            return
        }
        if (snapshot.searching || snapshot.fetchingInfo) return

        val seq = searchSeq.get()
        val tab = snapshot.activeTab
        val site = snapshot.moreSite
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    searching = true,
                    hasSearched = true,
                    searchResults = emptyList(),
                    searchPageTitle = null,
                    error = null,
                    statusMessage = null,
                )
            }
            try {
                DownloadEngine.ensureReady(appContext)
                val page = SearchEngine.search(
                    tab = tab,
                    query = raw,
                    moreSite = site,
                    cookiePath = cookiePath(listOf(raw)),
                )
                if (seq != searchSeq.get()) return@launch
                val version = DownloadEngine.versionName(appContext)
                _uiState.update {
                    it.copy(
                        searching = false,
                        searchResults = page.results,
                        searchPageTitle = page.title,
                        hasSearched = true,
                        engineReady = true,
                        enginePreparing = false,
                        engineVersion = version,
                    )
                }
            } catch (e: Exception) {
                if (seq != searchSeq.get()) return@launch
                _uiState.update {
                    it.copy(
                        searching = false,
                        error = "جستجو ناموفق بود: ${friendly(e)}",
                    )
                }
            }
        }
    }

    fun openResult(result: SearchResult) {
        val snapshot = _uiState.value
        if (snapshot.fetchingInfo || snapshot.loadingResultId != null) return
        fetchInfo(result.url, resultId = result.id)
    }

    private fun fetchInfo(url: String, resultId: String?) {
        val sanitized = extractUrl(url) ?: run {
            _uiState.update { it.copy(error = "لینک باید با http یا https شروع شود.") }
            return
        }
        if (_uiState.value.fetchingInfo || _uiState.value.loadingResultId != null) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    fetchingInfo = resultId == null,
                    loadingResultId = resultId,
                    error = null,
                    statusMessage = null,
                    info = null,
                    infoUrl = null,
                    infoAllowUnplayable = false,
                )
            }
            try {
                DownloadEngine.ensureReady(appContext)
                val cookies = cookiePath(listOf(sanitized))
                fun request(allowUnplayable: Boolean): YoutubeDLRequest =
                    YoutubeDLRequest(sanitized).apply {
                        // Preview a single video even when playlist download is enabled.
                        addOption("--no-playlist")
                        // Still return metadata and available formats when the
                        // default format selector cannot pick a stream.
                        addOption("--ignore-no-formats-error")
                        if (allowUnplayable) addOption("--allow-unplayable-formats")
                        cookies?.let { addOption("--cookies", it) }
                    }

                var resolvedInfo: VideoInfo? = null
                var allowUnplayable = false
                var firstError: Exception? = null
                try {
                    val normal = YoutubeDL.getInstance().getInfo(request(false))
                    resolvedInfo = normal
                    if (FormatSpec.exactFormats(normal).isEmpty()) {
                        val fallback = runCatching {
                            YoutubeDL.getInstance().getInfo(request(true))
                        }.getOrNull()
                        if (fallback != null && FormatSpec.exactFormats(fallback).isNotEmpty()) {
                            resolvedInfo = fallback
                            allowUnplayable = true
                        }
                    }
                } catch (e: Exception) {
                    firstError = e
                    val fallback = runCatching {
                        YoutubeDL.getInstance().getInfo(request(true))
                    }.getOrNull()
                    if (fallback != null) {
                        resolvedInfo = fallback
                        allowUnplayable = FormatSpec.exactFormats(fallback).isNotEmpty()
                    }
                }
                val info = resolvedInfo ?: throw (firstError ?: IllegalStateException("Failed to fetch video information"))
                val version = DownloadEngine.versionName(appContext)
                _uiState.update {
                    it.copy(
                        fetchingInfo = false,
                        loadingResultId = null,
                        info = info,
                        infoUrl = sanitized,
                        infoAllowUnplayable = allowUnplayable,
                        engineReady = true,
                        enginePreparing = false,
                        engineVersion = version,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        fetchingInfo = false,
                        loadingResultId = null,
                        error = "بررسی لینک ناموفق بود: ${friendly(e)}",
                    )
                }
            }
        }
    }

    fun closeFormatSheet() {
        _uiState.update { it.copy(info = null, infoUrl = null, infoAllowUnplayable = false) }
    }

    fun onPlaylistToggle(value: Boolean) {
        _uiState.update { it.copy(playlist = value) }
    }

    // ---------------------------------------------------------------------
    // Subscriptions
    // ---------------------------------------------------------------------

    fun addSubscription(input: String) {
        val url = SearchEngine.normalizeChannelUrl(input)
        if (url == null) {
            _uiState.update {
                it.copy(error = "لینک کانال معتبر نیست. لینک کانال یا @نام را وارد کن.")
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
                    statusMessage = "این کانال از قبل دنبال می‌شود.",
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
                statusMessage = "کانال به اشتراک‌ها اضافه شد.",
            )
        }
        loadSubscription(item.id)
    }

    fun toggleSubscription(channelUrl: String?, channelName: String?, thumbnail: String?) {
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
                statusMessage = "کانال به اشتراک‌ها اضافه شد.",
                error = null,
            )
        }
    }

    fun removeSubscription(id: String) {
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
                statusMessage = "اشتراک حذف شد.",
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

    fun selectSubscription(id: String) {
        if (_uiState.value.selectedSubscriptionId == id && _uiState.value.searchResults.isNotEmpty()) return
        _uiState.update { it.copy(selectedSubscriptionId = id) }
        loadSubscription(id)
    }

    private fun ensureSubscriptionLoaded() {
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

    private fun loadSubscription(id: String) {
        val subscription = _uiState.value.subscriptions.firstOrNull { it.id == id } ?: return
        val seq = subSeq.incrementAndGet()
        searchSeq.incrementAndGet()
        viewModelScope.launch(Dispatchers.IO) {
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
                val page = SearchEngine.channelLatest(
                    url = subscription.url,
                    cookiePath = cookiePath(listOf(subscription.url)),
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
                        error = "دریافت ویدیوهای کانال ناموفق بود: ${friendly(e)}",
                    )
                }
            }
        }
    }

    private fun guessChannelTitle(url: String): String {
        val tail = url.substringAfterLast('/').takeIf { it.isNotBlank() && !it.startsWith("channel") }
        return tail ?: url
    }

    // ---------------------------------------------------------------------
    // Format sheet -> queue
    // ---------------------------------------------------------------------

    fun setRememberChoice(value: Boolean) {
        prefs.edit().putBoolean(KEY_REMEMBER_CHOICE, value).apply()
        _uiState.update { it.copy(rememberChoice = value) }
    }

    fun enqueueSelection(selection: DownloadSelection) {
        val state = _uiState.value
        val url = state.infoUrl ?: state.info?.webpageUrl ?: state.info?.url ?: state.url
        val title = state.info?.title?.takeIf { it.isNotBlank() }
            ?: state.info?.fulltitle?.takeIf { it.isNotBlank() }
            ?: url
        val item = QueueItem(
            id = UUID.randomUUID().toString(),
            url = url,
            title = title,
            thumbnail = state.info?.thumbnail,
            formatLabel = selection.label,
            presetKey = selection.presetKey,
            selector = selection.formatSelector,
            audioOnly = selection.audioOnly,
            mergeOutputFormat = selection.mergeOutputFormat,
            allowUnplayable = selection.allowUnplayable,
            customFileName = selection.customFileName,
            playlist = state.playlist,
        )
        var rememberedMedia = state.lastMediaType
        var rememberedFormatId = state.lastFormatId
        var rememberedPreset = state.lastPresetKey
        if (state.rememberChoice) {
            rememberedMedia = selection.mediaType
                ?: if (selection.audioOnly) "audio" else "video"
            rememberedFormatId = selection.formatId
            rememberedPreset = selection.presetKey
            val editor = prefs.edit().putString(KEY_LAST_MEDIA_TYPE, rememberedMedia)
            if (!rememberedFormatId.isNullOrBlank()) {
                editor.putString(KEY_LAST_FORMAT_ID, rememberedFormatId)
            } else {
                editor.remove(KEY_LAST_FORMAT_ID)
            }
            if (!rememberedPreset.isNullOrBlank()) {
                editor.putString(KEY_LAST_PRESET_KEY, rememberedPreset)
            } else {
                editor.remove(KEY_LAST_PRESET_KEY)
            }
            editor.apply()
        }
        mutateQueue(persist = true) { it + item }
        _uiState.update {
            it.copy(
                info = null,
                infoUrl = null,
                infoAllowUnplayable = false,
                statusMessage = "به صف دانلود اضافه شد: ${selection.label}",
                error = null,
                lastMediaType = rememberedMedia,
                lastFormatId = rememberedFormatId,
                lastPresetKey = rememberedPreset,
            )
        }
        queueSignal.trySend(Unit)
    }

    // ---------------------------------------------------------------------
    // Queue operations and sequential worker
    // ---------------------------------------------------------------------

    fun cancelQueueItem(id: String) {
        synchronized(queueLock) {
            val item = _uiState.value.queue.firstOrNull { it.id == id } ?: return
            val wasDownloading = item.status == QueueStatus.DOWNLOADING
            if (wasDownloading) {
                canceledIds.add(id)
                runCatching { YoutubeDL.getInstance().destroyProcessById(processIdFor(id)) }
            }
            val next = _uiState.value.queue.filterNot { it.id == id }
            queueStore.save(next)
            _uiState.update {
                it.copy(
                    queue = next,
                    statusMessage = if (wasDownloading) "دانلود لغو شد." else "از صف حذف شد.",
                    error = null,
                )
            }
        }
    }

    fun retryQueueItem(id: String) {
        canceledIds.remove(id)
        val changed = mutateQueue(persist = true) { queue ->
            queue.map { item ->
                if (item.id == id && (item.status == QueueStatus.FAILED || item.status == QueueStatus.CANCELED)) {
                    item.copy(
                        status = QueueStatus.QUEUED,
                        progress = 0f,
                        etaSeconds = -1L,
                        message = null,
                        outputPath = null,
                    )
                } else {
                    item
                }
            }
        }
        if (changed.any { it.id == id && it.status == QueueStatus.QUEUED }) {
            queueSignal.trySend(Unit)
        }
    }

    private fun mutateQueue(
        persist: Boolean,
        transform: (List<QueueItem>) -> List<QueueItem>,
    ): List<QueueItem> {
        synchronized(queueLock) {
            val current = _uiState.value.queue
            val next = transform(current)
            if (next != current) {
                if (persist) queueStore.save(next)
                _uiState.update { it.copy(queue = next) }
            }
            return next
        }
    }

    private fun processQueueItem(item: QueueItem) {
        if (canceledIds.contains(item.id)) return
        val started = mutateQueue(persist = true) { queue ->
            queue.map { q ->
                if (q.id == item.id && q.status == QueueStatus.QUEUED) {
                    q.copy(
                        status = QueueStatus.DOWNLOADING,
                        progress = 0f,
                        etaSeconds = -1L,
                        message = null,
                    )
                } else {
                    q
                }
            }
        }
        val active = started.firstOrNull { it.id == item.id && it.status == QueueStatus.DOWNLOADING }
            ?: return
        val processId = processIdFor(active.id)
        val startedAt = System.currentTimeMillis() - 1000L
        try {
            DownloadEngine.ensureReady(appContext)
            if (canceledIds.contains(active.id) || _uiState.value.queue.none { it.id == active.id }) return

            val dir = DownloadEngine.downloadDir()
            if (!dir.exists() && !dir.mkdirs()) {
                throw IllegalStateException("ساخت پوشه دانلود ناموفق بود: ${dir.absolutePath}")
            }
            val template = FormatSpec.outputTemplate(dir.absolutePath, active.customFileName, active.playlist)
            val selection = DownloadSelection(
                label = active.formatLabel,
                presetKey = active.presetKey,
                formatSelector = active.selector,
                audioOnly = active.audioOnly,
                mergeOutputFormat = active.mergeOutputFormat,
                allowUnplayable = active.allowUnplayable,
            )
            val request = YoutubeDLRequest(active.url)
            FormatSpec.optionsForSelection(selection, template, active.playlist)
                .forEach { opt ->
                    if (opt.value != null) request.addOption(opt.name, opt.value)
                    else request.addOption(opt.name)
                }
            cookiePath(listOf(active.url))?.let { request.addOption("--cookies", it) }
            val callback: (Float, Long, String) -> Unit = { progress, eta, _ ->
                if (canceledIds.contains(active.id)) {
                    runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                } else if (progress >= 0f) {
                    mutateQueue(persist = false) { queue ->
                        queue.map { q ->
                            if (q.id == active.id && q.status == QueueStatus.DOWNLOADING) {
                                q.copy(
                                    progress = progress.coerceIn(0f, 100f),
                                    etaSeconds = eta,
                                )
                            } else {
                                q
                            }
                        }
                    }
                }
            }
            if (canceledIds.contains(active.id) || _uiState.value.queue.none { it.id == active.id }) return

            YoutubeDL.getInstance().execute(request, processId, false, callback)

            if (canceledIds.contains(active.id) || _uiState.value.queue.none { it.id == active.id }) return

            val newFiles = dir.listFiles()
                ?.filter { it.isFile && it.lastModified() >= startedAt }
                ?.sortedByDescending { it.lastModified() }
                .orEmpty()
            val outputPath = newFiles.firstOrNull()?.absolutePath
            val entry = HistoryItem(
                id = UUID.randomUUID().toString(),
                title = active.title.ifBlank { active.url },
                url = active.url,
                formatLabel = active.formatLabel,
                thumbnail = active.thumbnail,
                path = outputPath,
                timestamp = System.currentTimeMillis(),
                sizeBytes = newFiles.firstOrNull()?.length() ?: 0L,
            )
            val history = historyStore.add(entry)
            mutateQueue(persist = true) { queue -> queue.filterNot { it.id == active.id } }
            val doneMessage = "دانلود کامل شد: ${newFiles.firstOrNull()?.name ?: active.title}"
            _uiState.update {
                it.copy(
                    history = history,
                    statusMessage = doneMessage,
                    error = null,
                )
            }
        } catch (e: YoutubeDL.CanceledException) {
            mutateQueue(persist = true) { queue -> queue.filterNot { it.id == active.id } }
            _uiState.update { it.copy(statusMessage = "دانلود لغو شد.", error = null) }
        } catch (e: Exception) {
            if (_uiState.value.queue.any { it.id == active.id }) {
                val reason = friendly(e)
                mutateQueue(persist = true) { queue ->
                    queue.map { q ->
                        if (q.id == active.id) {
                            q.copy(
                                status = QueueStatus.FAILED,
                                etaSeconds = -1L,
                                message = reason,
                            )
                        } else {
                            q
                        }
                    }
                }
                _uiState.update {
                    it.copy(error = "دانلود ناموفق بود: $reason")
                }
            } else {
                _uiState.update { it.copy(statusMessage = "دانلود لغو شد.", error = null) }
            }
        } finally {
            canceledIds.remove(active.id)
        }
    }

    private fun processIdFor(id: String): String = "snapforge-$id"

    // ---------------------------------------------------------------------
    // History / settings
    // ---------------------------------------------------------------------

    fun removeHistory(id: String) {
        _uiState.update { it.copy(history = historyStore.remove(id)) }
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = historyStore.clear()) }
    }

    fun selectTheme(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.key).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(error = null, statusMessage = null) }
    }

    fun updateEngine() {
        if (_uiState.value.engineUpdating) return
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(engineUpdating = true, engineMessage = null, error = null)
            }
            try {
                DownloadEngine.ensureReady(appContext)
                val status = DownloadEngine.update(appContext)
                val version = DownloadEngine.versionName(appContext)
                val message = if (status == YoutubeDL.UpdateStatus.DONE) {
                    "موتور yt-dlp با موفقیت به‌روز شد."
                } else {
                    "موتور yt-dlp از قبل به‌روز است."
                }
                _uiState.update {
                    it.copy(
                        engineUpdating = false,
                        engineReady = true,
                        enginePreparing = false,
                        engineVersion = version,
                        engineMessage = message,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        engineUpdating = false,
                        engineMessage = "به‌روزرسانی موتور ناموفق بود: ${friendly(e)}",
                    )
                }
            }
        }
    }

    private fun friendly(e: Throwable): String {
        val lines = e.message?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toList()
            .orEmpty()
        val message = (lines.lastOrNull() ?: e.javaClass.simpleName).take(400)
        return when {
            message.contains("Requested format is not available", ignoreCase = true) ->
                "فرمت انتخاب‌شده در دسترس نیست؛ لطفاً از فهرست فرمت‌ها گزینه دیگری انتخاب کن یا موتور دانلود را به‌روز کن."
            message.contains("No video formats found", ignoreCase = true) ->
                "فرمت قابل دانلودی برای این لینک پیدا نشد."
            else -> message
        }
    }

    override fun onCleared() {
        queueSignal.close()
        super.onCleared()
    }

    private companion object {
        const val PREFS = "snapforge_prefs"
        const val KEY_THEME = "theme_mode"
        const val KEY_REMEMBER_CHOICE = "remember_choice"
        const val KEY_LAST_MEDIA_TYPE = "last_media_type"
        const val KEY_LAST_FORMAT_ID = "last_format_id"
        const val KEY_LAST_PRESET_KEY = "last_preset_key"
    }
}
