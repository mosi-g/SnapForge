package com.mosi.snapforge.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mosi.snapforge.data.HistoryStore
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.data.SubscriptionStore
import com.mosi.snapforge.data.AppLanguage
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.CookieStore
import com.mosi.snapforge.engine.DownloadEngine
import com.mosi.snapforge.engine.DownloadQueueManager
import com.mosi.snapforge.engine.LinkGuard
import com.mosi.snapforge.engine.MoreSite
import com.mosi.snapforge.engine.SearchTab
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class MainViewModel(app: Application) : AndroidViewModel(app) {
    internal val appContext = app.applicationContext
    internal val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    internal val historyStore = HistoryStore(appContext)
    internal val subscriptionStore = SubscriptionStore(appContext)
    internal val searchSeq = AtomicInteger(0)
    internal val subSeq = AtomicInteger(0)
    // Link-check cache: re-opening the same link within 10 min is instant
    // instead of a fresh yt-dlp probe.
    internal data class CachedInfo(val at: Long, val info: VideoInfo, val allowUnplayable: Boolean, val infoJsonPath: String?)
    internal val infoCache = ConcurrentHashMap<String, CachedInfo>()

    /** Last page visited in the built-in browser, restored when it reopens. */
    var lastBrowserUrl: String? = null
        private set

    // v8: the queue is owned by DownloadQueueManager + DownloadService
    // (foreground service), not by this ViewModel, so downloads continue
    // when the UI is closed. The UI only observes manager state.
    private val initialQueue: List<QueueItem> = run {
        DownloadQueueManager.init(appContext)
        DownloadQueueManager.queue.value
    }

    internal val _uiState = MutableStateFlow(
        DownloadUiState(
            history = historyStore.load(),
            queue = initialQueue,
            subscriptions = subscriptionStore.load(),
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME, null)),
            language = AppLanguage.fromKey(prefs.getString(KEY_LANGUAGE, null)),
            rememberChoice = prefs.getBoolean(KEY_REMEMBER_CHOICE, true),
            lastMediaType = prefs.getString(KEY_LAST_MEDIA_TYPE, null),
            lastFormatId = prefs.getString(KEY_LAST_FORMAT_ID, null),
            lastPresetKey = prefs.getString(KEY_LAST_PRESET_KEY, null),
        )
    )
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    init {
        prepareEngine()
        viewModelScope.launch {
            DownloadQueueManager.queue.collect { queue ->
                _uiState.update { it.copy(queue = queue) }
            }
        }
        // Only events newer than this ViewModel are shown; a completion
        // that happened while the UI was closed is already reflected in
        // the history list loaded at start.
        var lastEventSeq = DownloadQueueManager.events.value?.seq ?: 0L
        viewModelScope.launch {
            DownloadQueueManager.events.collect { event ->
                if (event == null || event.seq <= lastEventSeq) return@collect
                lastEventSeq = event.seq
                _uiState.update { state ->
                    state.copy(
                        history = if (event.historyChanged) historyStore.load() else state.history,
                        statusMessage = if (event.isError) state.statusMessage else event.message,
                        error = if (event.isError) event.message else null,
                    )
                }
            }
        }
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
                            error = strings.enginePrepareFailed(friendly(e)),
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
        // START_URL is remembered too, so logging out / going to the
        // start page does not restore the previous site next time.
        if (url.startsWith("http://") || url.startsWith("https://") ||
            url == com.mosi.snapforge.engine.BrowserSupport.START_URL
        ) {
            lastBrowserUrl = url
        }
    }

    /** Closes the browser, loads the page's URL into SnapForge and previews it. */
    fun onBrowserUrl(rawUrl: String) {
        val url = extractUrl(rawUrl) ?: return
        if (LinkGuard.isPrivateOrLocalUrl(url)) {
            _uiState.update {
                it.copy(url = url, error = strings.privateLinkError, statusMessage = null)
            }
            return
        }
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
    internal fun cookiePath(extraUrls: List<String?> = emptyList()): String? {
        val extras = buildList {
            lastBrowserUrl?.let { add(it) }
            extraUrls.forEach { if (!it.isNullOrBlank()) add(it) }
        }
        return runCatching {
            CookieStore.export(appContext, extras)?.absolutePath
        }.getOrNull()
    }

    /** Deletes a per-job cookie file; call in finally after every job. */
    internal fun deleteCookieFile(path: String?) {
        CookieStore.deleteExported(appContext, path)
    }

    fun reportError(message: String) {
        _uiState.update { it.copy(error = message, statusMessage = null) }
    }

    /**
     * A link shared/viewed into SnapForge from another app is never
     * processed automatically: it only fills the field and waits in
     * [DownloadUiState.pendingSharedLink] for the confirmation dialog.
     * Local/private addresses are rejected outright, dialog or not.
     */
    fun onSharedLink(raw: String) {
        val url = extractUrl(raw) ?: return
        if (LinkGuard.isPrivateOrLocalUrl(url)) {
            _uiState.update {
                it.copy(
                    url = url,
                    pendingSharedLink = null,
                    error = strings.privateLinkError,
                    statusMessage = null,
                )
            }
            return
        }
        _uiState.update {
            it.copy(url = url, pendingSharedLink = url, error = null, statusMessage = null)
        }
    }

    fun confirmSharedLink() {
        val url = _uiState.value.pendingSharedLink ?: return
        if (LinkGuard.isPrivateOrLocalUrl(url)) {
            _uiState.update {
                it.copy(pendingSharedLink = null, error = strings.privateLinkError)
            }
            return
        }
        searchSeq.incrementAndGet()
        _uiState.update {
            it.copy(
                url = url,
                pendingSharedLink = null,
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

    fun dismissSharedLink() {
        _uiState.update {
            it.copy(pendingSharedLink = null, statusMessage = strings.sharedLinkIgnored)
        }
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

    fun closeFormatSheet() {
        _uiState.update {
            it.copy(info = null, infoUrl = null, infoAllowUnplayable = false, infoJsonPath = null)
        }
    }

    fun onPlaylistToggle(value: Boolean) {
        _uiState.update { it.copy(playlist = value) }
    }

    fun setRememberChoice(value: Boolean) {
        prefs.edit().putBoolean(KEY_REMEMBER_CHOICE, value).apply()
        _uiState.update { it.copy(rememberChoice = value) }
    }

    // ---------------------------------------------------------------------
    // History / settings
    // ---------------------------------------------------------------------

    fun removeHistory(id: String) {
        _uiState.update { it.copy(history = historyStore.remove(id)) }
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = historyStore.clear()) }
    }

    fun selectLanguage(language: AppLanguage) {
        prefs.edit().putString(KEY_LANGUAGE, language.key).apply()
        _uiState.update { it.copy(language = language) }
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
                    strings.engineUpdated
                } else {
                    strings.engineAlreadyUpdated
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
                        engineMessage = strings.engineUpdateFailed(friendly(e)),
                    )
                }
            }
        }
    }

    /** Strings in the language active right now (for stored messages). */
    internal val strings: SnapStrings
        get() = stringsFor(_uiState.value.language)

    internal fun friendly(e: Throwable): String =
        strings.friendlyError(e.message, e.javaClass.simpleName)

}

internal const val PREFS = "snapforge_prefs"
internal const val KEY_THEME = "theme_mode"
internal const val KEY_LANGUAGE = "app_language"
internal const val KEY_REMEMBER_CHOICE = "remember_choice"
internal const val KEY_LAST_MEDIA_TYPE = "last_media_type"
internal const val KEY_LAST_FORMAT_ID = "last_format_id"
internal const val KEY_LAST_PRESET_KEY = "last_preset_key"
