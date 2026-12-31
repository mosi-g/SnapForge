package com.mosi.snapforge.ui

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.HistoryStore
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.DownloadEngine
import com.mosi.snapforge.engine.DownloadFormat
import com.mosi.snapforge.engine.FormatSpec
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.mapper.VideoInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID

data class DownloadUiState(
    val url: String = "",
    val selectedFormat: DownloadFormat = DownloadFormat.VIDEO_720,
    val playlist: Boolean = false,
    val info: VideoInfo? = null,
    val fetching: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val etaSeconds: Long = -1L,
    val statusMessage: String? = null,
    val error: String? = null,
    val enginePreparing: Boolean = true,
    val engineReady: Boolean = false,
    val engineVersion: String = "",
    val engineUpdating: Boolean = false,
    val engineMessage: String? = null,
    val history: List<HistoryItem> = emptyList(),
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val appContext = app.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val historyStore = HistoryStore(appContext)

    private val _uiState = MutableStateFlow(
        DownloadUiState(
            history = historyStore.load(),
            themeMode = ThemeMode.fromKey(prefs.getString(KEY_THEME, null)),
        )
    )
    val uiState: StateFlow<DownloadUiState> = _uiState.asStateFlow()

    init {
        prepareEngine()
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

    fun onUrlChange(value: String) {
        _uiState.update { it.copy(url = value, error = null, statusMessage = null) }
    }

    fun onFormatSelect(format: DownloadFormat) {
        _uiState.update { it.copy(selectedFormat = format) }
    }

    fun onPlaylistToggle(value: Boolean) {
        _uiState.update { it.copy(playlist = value) }
    }

    fun selectTheme(mode: ThemeMode) {
        prefs.edit().putString(KEY_THEME, mode.key).apply()
        _uiState.update { it.copy(themeMode = mode) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(error = null, statusMessage = null) }
    }

    fun fetchInfo() {
        val url = _uiState.value.url.trim()
        if (url.isBlank() || _uiState.value.fetching) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            _uiState.update { it.copy(error = "لینک باید با http یا https شروع شود.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(fetching = true, error = null, statusMessage = null, info = null)
            }
            try {
                DownloadEngine.ensureReady(appContext)
                val request = YoutubeDLRequest(url)
                if (!_uiState.value.playlist) request.addOption("--no-playlist")
                val info = YoutubeDL.getInstance().getInfo(request)
                val version = DownloadEngine.versionName(appContext)
                _uiState.update {
                    it.copy(
                        fetching = false,
                        info = info,
                        engineReady = true,
                        enginePreparing = false,
                        engineVersion = version,
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        fetching = false,
                        error = "بررسی لینک ناموفق بود: ${friendly(e)}",
                    )
                }
            }
        }
    }

    fun startDownload() {
        val snapshot = _uiState.value
        val url = snapshot.url.trim()
        if (url.isBlank() || snapshot.downloading) return
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            _uiState.update { it.copy(error = "لینک باید با http یا https شروع شود.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update {
                it.copy(
                    downloading = true,
                    progress = 0f,
                    etaSeconds = -1L,
                    error = null,
                    statusMessage = null,
                )
            }
            val startedAt = System.currentTimeMillis() - 1000L
            try {
                DownloadEngine.ensureReady(appContext)
                val dir = DownloadEngine.downloadDir()
                if (!dir.exists() && !dir.mkdirs()) {
                    throw IllegalStateException("ساخت پوشه دانلود ناموفق بود: ${dir.absolutePath}")
                }
                val template = File(dir, "%(title)s [%(id)s].%(ext)s").absolutePath
                val request = YoutubeDLRequest(url)
                FormatSpec.options(snapshot.selectedFormat, template, snapshot.playlist)
                    .forEach { opt ->
                        if (opt.value != null) request.addOption(opt.name, opt.value)
                        else request.addOption(opt.name)
                    }
                val callback: (Float, Long, String) -> Unit = { progress, eta, _ ->
                    if (progress >= 0f) {
                        _uiState.update {
                            it.copy(
                                progress = progress.coerceIn(0f, 100f),
                                etaSeconds = eta,
                            )
                        }
                    }
                }
                YoutubeDL.getInstance().execute(request, PROCESS_ID, false, callback)

                val newFiles = dir.listFiles()
                    ?.filter { it.isFile && it.lastModified() >= startedAt }
                    ?.sortedByDescending { it.lastModified() }
                    .orEmpty()
                val title = snapshot.info?.title?.takeIf { it.isNotBlank() } ?: url
                val entry = HistoryItem(
                    id = UUID.randomUUID().toString(),
                    title = title,
                    url = url,
                    formatKey = snapshot.selectedFormat.key,
                    path = newFiles.firstOrNull()?.absolutePath,
                    timestamp = System.currentTimeMillis(),
                )
                val history = historyStore.add(entry)
                val doneMessage = when {
                    snapshot.selectedFormat == DownloadFormat.SUBTITLES ->
                        "زیرنویس‌ها ذخیره شدند."
                    newFiles.isEmpty() -> "دانلود تمام شد."
                    else -> "دانلود کامل شد: ${newFiles.first().name}"
                }
                _uiState.update {
                    it.copy(
                        downloading = false,
                        progress = 100f,
                        etaSeconds = -1L,
                        history = history,
                        statusMessage = doneMessage,
                    )
                }
            } catch (e: YoutubeDL.CanceledException) {
                _uiState.update {
                    it.copy(
                        downloading = false,
                        etaSeconds = -1L,
                        statusMessage = "دانلود لغو شد.",
                    )
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        downloading = false,
                        etaSeconds = -1L,
                        error = "دانلود ناموفق بود: ${friendly(e)}",
                    )
                }
            }
        }
    }

    fun cancelDownload() {
        runCatching { YoutubeDL.getInstance().destroyProcessById(PROCESS_ID) }
    }

    fun removeHistory(id: String) {
        _uiState.update { it.copy(history = historyStore.remove(id)) }
    }

    fun clearHistory() {
        _uiState.update { it.copy(history = historyStore.clear()) }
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
        return (lines.lastOrNull() ?: e.javaClass.simpleName).take(400)
    }

    private companion object {
        const val PREFS = "snapforge_prefs"
        const val KEY_THEME = "theme_mode"
        const val PROCESS_ID = "snapforge-download"
    }
}
