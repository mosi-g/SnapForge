package com.mosi.snapforge.ui

import androidx.lifecycle.viewModelScope
import com.mosi.snapforge.engine.DownloadEngine
import com.mosi.snapforge.engine.ErrorSupport
import com.mosi.snapforge.engine.FormatSpec
import com.mosi.snapforge.engine.InfoJsonStore
import com.mosi.snapforge.engine.LinkGuard
import com.mosi.snapforge.engine.PersistentEngine
import com.mosi.snapforge.engine.SearchEngine
import com.mosi.snapforge.engine.SearchResult
import com.mosi.snapforge.engine.SearchTab
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File

/** Home search + link preview, split from MainViewModel unchanged. */

internal fun MainViewModel.submitHomeInput() {
    val snapshot = _uiState.value
    if (snapshot.activeTab == SearchTab.SUBS) return
    val raw = snapshot.url.trim()
    if (raw.isBlank()) {
        _uiState.update {
            it.copy(
                error = if (snapshot.activeTab == SearchTab.SEARCH) {
                    strings.enterLinkOrSearch
                } else {
                    strings.enterSearchQuery
                }
            )
        }
        return
    }
    val url = extractUrl(raw)
    if (url != null) {
        if (LinkGuard.isPrivateOrLocalUrl(url)) {
            _uiState.update { it.copy(error = strings.privateLinkError, statusMessage = null) }
            return
        }
        fetchInfo(url, resultId = null)
        return
    }
    if (LinkGuard.looksLikePrivateAddressInput(raw)) {
        _uiState.update { it.copy(error = strings.privateLinkError, statusMessage = null) }
        return
    }
    if (snapshot.searching || snapshot.fetchingInfo) return

    val seq = searchSeq.get()
    val tab = snapshot.activeTab
    val site = snapshot.moreSite
    viewModelScope.launch(Dispatchers.IO) {
        var cookies: String? = null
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
            cookies = cookiePath(listOf(raw))
            val page = SearchEngine.search(
                context = appContext,
                tab = tab,
                query = raw,
                moreSite = site,
                cookiePath = cookies,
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
                    error = strings.searchFailed(friendly(e)),
                )
            }
        } finally {
            deleteCookieFile(cookies)
        }
    }
}

internal fun MainViewModel.openResult(result: SearchResult) {
    val snapshot = _uiState.value
    if (snapshot.fetchingInfo || snapshot.loadingResultId != null) return
    fetchInfo(result.url, resultId = result.id)
}

internal fun MainViewModel.fetchInfo(url: String, resultId: String?) {
    val sanitized = extractUrl(url) ?: run {
        _uiState.update { it.copy(error = strings.linkMustStartHttp) }
        return
    }
    if (LinkGuard.isPrivateOrLocalUrl(sanitized)) {
        _uiState.update { it.copy(error = strings.privateLinkError, statusMessage = null) }
        return
    }
    if (_uiState.value.fetchingInfo || _uiState.value.loadingResultId != null) return
    viewModelScope.launch(Dispatchers.IO) {
        var cookies: String? = null
        _uiState.update {
            it.copy(
                fetchingInfo = resultId == null,
                loadingResultId = resultId,
                error = null,
                statusMessage = null,
                info = null,
                infoUrl = null,
                infoAllowUnplayable = false,
                infoJsonPath = null,
            )
        }
        try {
            infoCache[sanitized]?.takeIf { System.currentTimeMillis() - it.at < 600_000L }?.let { cached ->
                _uiState.update {
                    it.copy(fetchingInfo = false, loadingResultId = null, info = cached.info,
                        infoUrl = sanitized, infoAllowUnplayable = cached.allowUnplayable,
                        infoJsonPath = InfoJsonStore.freshFile(appContext, sanitized)?.absolutePath)
                }
                return@launch
            }
            DownloadEngine.ensureReady(appContext)
            cookies = cookiePath(listOf(sanitized))
            fun request(allowUnplayable: Boolean, dumpJson: Boolean = true): YoutubeDLRequest =
                YoutubeDLRequest(sanitized).apply {
                    // Preview a single video even when playlist download is enabled.
                    addOption("--no-playlist")
                    // Still return metadata and available formats when the
                    // default format selector cannot pick a stream.
                    addOption("--ignore-no-formats-error")
                    addOption("--no-warnings")
                    addOption("--socket-timeout", "10")
                    // v11: one retry in the link check only, so a
                    // single transient VPN hiccup does not fail it;
                    // more would hang on a dead route. Downloads
                    // and search keep 0 (fail fast, manual retry).
                    addOption("--retries", "1")
                    // v13: enable yt-dlp cache (YouTube player/nsig
                    // data) instead of recomputing via QuickJS on
                    // every check; cacheDir is app-private and the
                    // system may clear it under storage pressure.
                    addOption("--cache-dir", File(appContext.cacheDir, "yt-dlp").absolutePath)
                    addOption("--extractor-retries", "1")
                    // v8: dump the full info dict so it can be saved
                    // and reused via --load-info-json at download
                    // time instead of probing a second time.
                    if (dumpJson) addOption("--dump-single-json")
                    if (allowUnplayable) addOption("--allow-unplayable-formats")
                    cookies?.let { addOption("--cookies", it) }
                }

            // One probe: returns the parsed info plus the raw JSON
            // to save for --load-info-json. Parsing reuses the same
            // Jackson mapper youtubedl-android's getInfo uses (via
            // reflection, so no new compile dependency); if that
            // ever fails, fall back to getInfo for the UI and keep
            // the raw JSON for the download.
            fun probe(allowUnplayable: Boolean): Pair<VideoInfo, String?> {
                // v10: warm persistent engine, cold fallback inside.
                val response = PersistentEngine.execute(appContext, request(allowUnplayable))
                val json = extractJsonObject(response.out)
                    ?: throw IllegalStateException("Failed to fetch video information")
                val info = parseVideoInfo(json)
                    ?: YoutubeDL.getInstance().getInfo(request(allowUnplayable, dumpJson = false))
                return info to json
            }

            var resolvedInfo: VideoInfo? = null
            var resolvedJson: String? = null
            var allowUnplayable = false
            var firstError: Exception? = null
            try {
                val (normal, normalJson) = probe(false)
                resolvedInfo = normal
                resolvedJson = normalJson
                if (normal.formats.isNullOrEmpty() && FormatSpec.exactFormats(normal).isEmpty()) {
                    val fallback = runCatching { probe(true) }.getOrNull()
                    if (fallback != null && FormatSpec.exactFormats(fallback.first).isNotEmpty()) {
                        resolvedInfo = fallback.first
                        resolvedJson = fallback.second
                        allowUnplayable = true
                    }
                }
            } catch (e: Exception) {
                firstError = e
                // v11: second probe ONLY for format errors. Network,
                // login and DRM failures cannot be fixed by
                // --allow-unplayable-formats; re-probing them just
                // doubled the wait on weak connections.
                if (ErrorSupport.shouldProbeUnplayable(e.message.orEmpty())) {
                    val fallback = runCatching { probe(true) }.getOrNull()
                    if (fallback != null) {
                        resolvedInfo = fallback.first
                        resolvedJson = fallback.second
                        allowUnplayable = FormatSpec.exactFormats(fallback.first).isNotEmpty()
                    }
                }
            }
            val info = resolvedInfo ?: throw (firstError ?: IllegalStateException("Failed to fetch video information"))
            // Save the chosen probe for --load-info-json reuse. A
            // failed save is not fatal: download re-probes the URL.
            val infoJsonPath = resolvedJson?.let {
                InfoJsonStore.save(appContext, sanitized, it)?.absolutePath
            }
            infoCache[sanitized] = MainViewModel.CachedInfo(System.currentTimeMillis(), info, allowUnplayable, infoJsonPath)
            val version = DownloadEngine.versionName(appContext)
            _uiState.update {
                it.copy(
                    fetchingInfo = false,
                    loadingResultId = null,
                    info = info,
                    infoUrl = sanitized,
                    infoAllowUnplayable = allowUnplayable,
                    infoJsonPath = infoJsonPath,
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
                    error = strings.linkCheckFailed(friendly(e)),
                )
            }
        } finally {
            // Probe job done (success, failure or cache hit): the
            // exported session-cookie file must not stay on disk.
            deleteCookieFile(cookies)
        }
    }
}

/** The JSON object inside yt-dlp stdout (first '{' to last '}'). */
internal fun MainViewModel.extractJsonObject(raw: String?): String? {
    val text = raw?.trim().orEmpty()
    val start = text.indexOf('{')
    val end = text.lastIndexOf('}')
    if (start < 0 || end <= start) return null
    return text.substring(start, end + 1)
}

/**
 * Parses probe JSON into [VideoInfo] with the Jackson databind
 * mapper that ships inside youtubedl-android (its getInfo does the
 * same), reached reflectively so the app needs no new dependency.
 * Returns null on any failure; the caller falls back to getInfo.
 */
internal fun MainViewModel.parseVideoInfo(json: String): VideoInfo? = runCatching {
    val mapperClass = Class.forName("com.fasterxml.jackson.databind.ObjectMapper")
    val mapper = mapperClass.getDeclaredConstructor().newInstance()
    val featureClass = Class.forName("com.fasterxml.jackson.databind.DeserializationFeature")
    val failOnUnknown = featureClass.getField("FAIL_ON_UNKNOWN_PROPERTIES").get(null)
    mapperClass
        .getMethod("configure", featureClass, Boolean::class.javaPrimitiveType)
        .invoke(mapper, failOnUnknown, false)
    mapperClass
        .getMethod("readValue", String::class.java, Class::class.java)
        .invoke(mapper, json, VideoInfo::class.java) as VideoInfo
}.getOrNull()

