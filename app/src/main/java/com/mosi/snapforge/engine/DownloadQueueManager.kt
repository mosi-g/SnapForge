package com.mosi.snapforge.engine

import android.content.Context
import com.mosi.snapforge.data.HistoryItem
import com.mosi.snapforge.data.HistoryStore
import com.mosi.snapforge.data.QueueItem
import com.mosi.snapforge.data.QueueStatus
import com.mosi.snapforge.data.QueueStore
import com.mosi.snapforge.service.DownloadService
import com.mosi.snapforge.ui.legacyStoragePermissionNeeded
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** One user-visible queue outcome (done / failed / canceled). */
data class QueueEvent(
    val seq: Long,
    val message: String,
    val isError: Boolean,
    val historyChanged: Boolean = false,
)

/**
 * Process-wide owner of the download queue (v8).
 *
 * Before v8 the queue worker lived in MainViewModel.viewModelScope, so
 * closing the app killed the queue. Now the worker is a plain daemon
 * thread in this singleton, kept alive by [DownloadService] (a
 * dataSync foreground service) while anything is queued/downloading.
 * The UI only observes [queue] / [events] and delegates
 * enqueue/cancel/retry here, so it can be destroyed and recreated
 * freely; a process kill is recovered on next [init], which re-queues
 * the interrupted item (yt-dlp resumes its .part file).
 */
object DownloadQueueManager {

    private val _queue = MutableStateFlow<List<QueueItem>>(emptyList())
    val queue: StateFlow<List<QueueItem>> = _queue.asStateFlow()

    private val _events = MutableStateFlow<QueueEvent?>(null)
    val events: StateFlow<QueueEvent?> = _events.asStateFlow()

    private val lock = Any()
    private val canceledIds = ConcurrentHashMap.newKeySet<String>()
    private val signal = LinkedBlockingQueue<Unit>()
    private val eventSeq = AtomicLong(0L)
    private val initialized = AtomicBoolean(false)
    private val workerStarted = AtomicBoolean(false)

    @Volatile
    private var appContext: Context? = null
    private var queueStore: QueueStore? = null
    private var historyStore: HistoryStore? = null

    /**
     * Loads the persisted queue once per process and starts the worker.
     * Safe to call from Application, the service and the ViewModel;
     * later calls are no-ops, so a recreated UI never resets a download
     * that is already running in this process.
     */
    fun init(context: Context) {
        val app = context.applicationContext
        synchronized(lock) {
            if (initialized.get()) return
            appContext = app
            val store = QueueStore(app)
            queueStore = store
            historyStore = HistoryStore(app)
            // A DOWNLOADING row at process start means the previous
            // process died mid-download: re-queue it (resumes .part).
            val loaded = store.load().map { item ->
                if (item.status == QueueStatus.DOWNLOADING) {
                    item.copy(status = QueueStatus.QUEUED, progress = 0f, etaSeconds = -1L)
                } else {
                    item
                }
            }
            _queue.value = loaded
            store.save(loaded)
            initialized.set(true)
        }
        startWorker()
        if (hasActive()) {
            signal.offer(Unit)
            ensureService()
        }
    }

    fun hasActive(): Boolean =
        _queue.value.any { it.status == QueueStatus.QUEUED || it.status == QueueStatus.DOWNLOADING }

    /** The item the notification should describe. */
    fun current(): QueueItem? =
        _queue.value.firstOrNull { it.status == QueueStatus.DOWNLOADING }
            ?: _queue.value.firstOrNull { it.status == QueueStatus.QUEUED }

    fun queuedCount(): Int = _queue.value.count { it.status == QueueStatus.QUEUED }

    fun enqueue(item: QueueItem) {
        mutate(persist = true) { it + item }
        signal.offer(Unit)
        ensureService()
    }

    fun cancel(id: String) {
        var message: String? = null
        var orphanInfoJson: String? = null
        synchronized(lock) {
            val item = _queue.value.firstOrNull { it.id == id } ?: return
            val wasDownloading = item.status == QueueStatus.DOWNLOADING
            if (wasDownloading) {
                canceledIds.add(id)
                // v10: warm worker first, cold process as fallback.
                // v11: cancel before the worker is ready is remembered
                // by PersistentEngine; either way sweep ffmpeg children
                // (merge/conversion) that outlive their Python parent.
                if (!PersistentEngine.cancel(processIdFor(id))) {
                    runCatching { YoutubeDL.getInstance().destroyProcessById(processIdFor(id)) }
                }
                PersistentEngine.killStrayFfmpeg()
            }
            val next = _queue.value.filterNot { it.id == id }
            queueStore?.save(next)
            _queue.value = next
            message = if (wasDownloading) "دانلود لغو شد." else "از صف حذف شد."
            if (item.infoJsonPath != null &&
                next.none { it.infoJsonPath == item.infoJsonPath }
            ) {
                orphanInfoJson = item.infoJsonPath
            }
        }
        orphanInfoJson?.let { path -> appContext?.let { InfoJsonStore.delete(it, path) } }
        message?.let { emit(it, isError = false) }
    }

    /** Notification cancel action: the downloading item, else the next queued. */
    fun cancelActive() {
        current()?.let { cancel(it.id) }
    }

    fun retry(id: String) {
        canceledIds.remove(id)
        // Same processId is reused; drop any remembered early cancel.
        PersistentEngine.clearCancel(processIdFor(id))
        val changed = mutate(persist = true) { queue ->
            queue.map { item ->
                if (item.id == id &&
                    (item.status == QueueStatus.FAILED || item.status == QueueStatus.CANCELED)
                ) {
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
            signal.offer(Unit)
            ensureService()
        }
    }

    /**
     * Starts the foreground service that keeps this process (and its
     * notification) alive. Best-effort: from a background process start
     * Android may refuse, in which case the worker still runs until the
     * process is reaped and the persisted queue resumes next launch.
     */
    private fun ensureService() {
        val app = appContext ?: return
        runCatching { DownloadService.start(app) }
    }

    private fun startWorker() {
        if (!workerStarted.compareAndSet(false, true)) return
        Thread({
            worker@ while (true) {
                try {
                    signal.take()
                    while (true) {
                        val next = _queue.value.firstOrNull { it.status == QueueStatus.QUEUED }
                            ?: break
                        processQueueItem(next)
                    }
                } catch (e: InterruptedException) {
                    break@worker
                } catch (e: Exception) {
                    // processQueueItem handles its own errors; never let
                    // the worker thread die with items still queued.
                }
            }
        }, "snapforge-download-queue").apply { isDaemon = true }.start()
    }

    private fun mutate(
        persist: Boolean,
        transform: (List<QueueItem>) -> List<QueueItem>,
    ): List<QueueItem> {
        synchronized(lock) {
            val current = _queue.value
            val next = transform(current)
            if (next != current) {
                if (persist) queueStore?.save(next)
                _queue.value = next
            }
            return next
        }
    }

    private fun emit(message: String, isError: Boolean, historyChanged: Boolean = false) {
        _events.value = QueueEvent(
            seq = eventSeq.incrementAndGet(),
            message = message,
            isError = isError,
            historyChanged = historyChanged,
        )
    }

    private fun processQueueItem(item: QueueItem) {
        val app = appContext ?: return
        if (canceledIds.contains(item.id)) return
        val started = mutate(persist = true) { queue ->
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
        val active = started.firstOrNull {
            it.id == item.id && it.status == QueueStatus.DOWNLOADING
        } ?: return
        val processId = processIdFor(active.id)
        val startedAt = System.currentTimeMillis() - 1000L
        var cookies: String? = null
        try {
            // Queued/restored items get the same checks as fresh links:
            // no local/private targets, and on Android 8/9 no writing to
            // public Downloads without the storage permission (the retry
            // button asks for it, then this runs again).
            if (LinkGuard.isPrivateOrLocalUrl(active.url)) {
                throw IllegalStateException(PRIVATE_LINK_ERROR)
            }
            if (legacyStoragePermissionNeeded(app)) {
                throw IllegalStateException(
                    "مجوز ذخیره‌سازی داده نشده است؛ «تلاش دوباره» را بزن و مجوز را بده تا دانلود در Downloads ذخیره شود."
                )
            }
            DownloadEngine.ensureReady(app)
            if (canceledIds.contains(active.id) || _queue.value.none { it.id == active.id }) return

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
            cookies = runCatching {
                CookieStore.export(app, listOf(active.url))?.absolutePath
            }.getOrNull()

            // v8: reuse the link-check probe instead of re-extracting.
            // Playlists never reuse it (the probe was --no-playlist, so
            // loading it would silently download one video only), and a
            // stale file is ignored because its signed URLs may be dead.
            val infoFile = if (active.playlist) {
                null
            } else {
                active.infoJsonPath?.let { File(it) }?.takeIf { InfoJsonStore.isFresh(it) }
            }

            var lastProgressAt = 0L
            var lastProgress = -1f
            val callback: (Float, Long, String) -> Unit = { progress, eta, _ ->
                if (canceledIds.contains(active.id)) {
                    if (!PersistentEngine.cancel(processId)) {
                        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
                    }
                    PersistentEngine.killStrayFfmpeg()
                } else if (progress >= 0f) {
                    val now = System.currentTimeMillis()
                    val clamped = progress.coerceIn(0f, 100f)
                    // Throttle: yt-dlp can report many times per second;
                    // the UI and notification do not need every tick.
                    if (clamped >= 100f || now - lastProgressAt >= 300L ||
                        kotlin.math.abs(clamped - lastProgress) >= 1f
                    ) {
                        lastProgressAt = now
                        lastProgress = clamped
                        mutate(persist = false) { queue ->
                            queue.map { q ->
                                if (q.id == active.id && q.status == QueueStatus.DOWNLOADING) {
                                    q.copy(progress = clamped, etaSeconds = eta)
                                } else {
                                    q
                                }
                            }
                        }
                    }
                }
            }

            fun buildRequest(useInfoJson: Boolean): YoutubeDLRequest {
                val request = YoutubeDLRequest(active.url)
                FormatSpec.optionsForSelection(selection, template, active.playlist)
                    .forEach { opt ->
                        if (opt.value != null) request.addOption(opt.name, opt.value)
                        else request.addOption(opt.name)
                    }
                // v13: same yt-dlp cache as the link check, so the
                // download reuses player data instead of QuickJS again.
                request.addOption("--cache-dir", File(app.cacheDir, "yt-dlp").absolutePath)
                cookies?.let { request.addOption("--cookies", it) }
                if (useInfoJson && infoFile != null) {
                    // The URL argument is ignored by yt-dlp in this mode
                    // ("URLs are ignored due to --load-info-json").
                    request.addOption("--load-info-json", infoFile.absolutePath)
                }
                return request
            }

            if (canceledIds.contains(active.id) || _queue.value.none { it.id == active.id }) return

            try {
                PersistentEngine.execute(app, buildRequest(infoFile != null), processId, callback)
            } catch (e: YoutubeDL.CanceledException) {
                throw e
            } catch (e: Exception) {
                // One gated fallback: stale/corrupt info-json re-probes
                // the page URL once. Network/login/DRM errors never take
                // this path (no-retry classes), and neither does an
                // error where yt-dlp already fell back internally.
                val canFallback = infoFile != null &&
                    !canceledIds.contains(active.id) &&
                    _queue.value.any { it.id == active.id } &&
                    ErrorSupport.shouldFallbackFromInfoJson(e.message.orEmpty())
                if (!canFallback) throw e
                InfoJsonStore.delete(app, infoFile?.absolutePath)
                lastProgress = -1f
                PersistentEngine.execute(app, buildRequest(false), processId, callback)
            }

            if (canceledIds.contains(active.id) || _queue.value.none { it.id == active.id }) return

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
            historyStore?.add(entry)
            mutate(persist = true) { queue -> queue.filterNot { it.id == active.id } }
            active.infoJsonPath?.let { path ->
                if (_queue.value.none { it.infoJsonPath == path }) {
                    InfoJsonStore.delete(app, path)
                }
            }
            emit(
                "دانلود کامل شد: ${newFiles.firstOrNull()?.name ?: active.title}",
                isError = false,
                historyChanged = true,
            )
        } catch (e: YoutubeDL.CanceledException) {
            mutate(persist = true) { queue -> queue.filterNot { it.id == active.id } }
            emit("دانلود لغو شد.", isError = false)
        } catch (e: Exception) {
            if (_queue.value.any { it.id == active.id }) {
                val reason = ErrorSupport.friendly(e.message, e.javaClass.simpleName)
                mutate(persist = true) { queue ->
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
                emit("دانلود ناموفق بود: $reason", isError = true)
            } else {
                emit("دانلود لغو شد.", isError = false)
            }
        } finally {
            // Download job done (success, failure or cancel): delete the
            // exported session-cookie file.
            CookieStore.deleteExported(app, cookies)
            canceledIds.remove(active.id)
        }
    }

    private fun processIdFor(id: String): String = "snapforge-$id"

    // Same wording as MainViewModel.PRIVATE_LINK_ERROR (kept in sync by hand;
    // that constant is private to the ViewModel).
    private const val PRIVATE_LINK_ERROR =
        "لینک‌های محلی/خصوصی (localhost، شبکه داخلی و مانند آن) برای امنیت پذیرفته نمی‌شوند."
}
