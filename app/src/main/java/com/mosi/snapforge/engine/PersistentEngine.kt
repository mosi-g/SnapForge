package com.mosi.snapforge.engine

import android.content.Context
import android.util.Log
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLException
import com.yausername.youtubedl_android.YoutubeDLRequest
import com.yausername.youtubedl_android.YoutubeDLResponse
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.File
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.util.UUID
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Persistent yt-dlp engine (v10): keep Python alive between jobs.
 *
 * youtubedl-android spawns a fresh Python process for every
 * [YoutubeDL.execute], so every link check / search / download paid
 * interpreter startup + importing ~1047 yt-dlp modules again. The
 * .pyc precompile (v9) cut that, but did not remove it.
 *
 * This pool keeps up to [MAX_WORKERS] long-lived Python processes
 * running assets/engine_daemon.py, which imports yt-dlp once and then
 * runs each job as yt_dlp.main(argv) in-process with exactly the argv
 * the cold path would use. Jobs are newline-delimited JSON; download
 * progress lines are streamed back as events.
 *
 * Safety rails, because a warm process is stateful where a cold one
 * was not:
 *  - a worker is recycled after [MAX_JOBS_PER_WORKER] jobs and killed
 *    after [IDLE_TIMEOUT_MS] idle (bounds leaked state and memory;
 *    one warm worker is ~55 MB RSS on the host, phone will differ);
 *  - if a worker dies, fails its handshake, or speaks garbage, the
 *    job is retried ONCE on the cold path ([YoutubeDL.execute]);
 *  - if both workers are busy the job goes cold immediately instead
 *    of queueing behind a long download (parallelism is preserved);
 *  - cancelling a download kills its worker AND its whole process
 *    tree (ffmpeg merge/conversion children included, v11); the
 *    .part file resumes as before;
 *  - a cancel that arrives before the job starts (worker still
 *    spawning, currentProcessId not set yet) is remembered and
 *    honoured at job start instead of being lost (v11);
 *  - spawning is single-flight: a job arriving while the warm-up
 *    worker is still starting waits for that same worker instead of
 *    spawning a second Python (v11);
 *  - engine updates shut the pool down first, so no worker keeps
 *    running the old yt-dlp from memory.
 *
 * Android may still kill the whole app process in the background;
 * that also kills the workers and the next launch simply respawns.
 * Nothing here needs a foreground service: while a download runs,
 * DownloadService already keeps the process alive.
 */
object PersistentEngine {

    private const val TAG = "SnapForgeEngine"
    private const val MAX_WORKERS = 2
    private const val MAX_JOBS_PER_WORKER = 25
    // v13: 5 -> 15 min idle. Returning to the app after a few
    // minutes no longer pays a fresh Python spawn; cost is ~55 MB
    // RSS held longer, and Android may kill the process anyway.
    internal const val IDLE_TIMEOUT_MS = 15 * 60 * 1000L
    // v13: 30 -> 15 s. A healthy spawn imports precompiled yt-dlp
    // in well under this even on a slow phone; a broken one must
    // not silently eat 30 s before the cold fallback starts.
    internal const val HANDSHAKE_TIMEOUT_MS = 15_000L

    private class Worker(
        val process: Process,
        val writer: BufferedWriter,
        val reader: BufferedReader,
        val pid: Int = -1,
    ) {
        @Volatile var busy = false
        @Volatile var jobs = 0
        @Volatile var lastUsedAt = System.currentTimeMillis()
        @Volatile var currentProcessId: String? = null
        @Volatile var canceled = false
        val alive: Boolean get() = try {
            process.isAlive
        } catch (_: Exception) {
            false
        }
    }

    private class DaemonDied(message: String) : Exception(message)

    private val lock = Any()
    private val workers = ArrayList<Worker>()
    private val reaperStarted = AtomicBoolean(false)

    // v11 single-flight spawn + early-cancel bookkeeping.
    private var spawning = 0
    private enum class JobState { STARTING, WARM, COLD }
    private val jobStates = HashMap<String, JobState>()
    private val pendingCancels = HashMap<String, Long>() // processId -> expiry

    private fun notifyLock() {
        (lock as java.lang.Object).notifyAll()
    }

    private fun prunePendingCancelsLocked() {
        val now = System.currentTimeMillis()
        pendingCancels.entries.removeAll { it.value < now }
    }

    /** Forget a remembered cancel (queue retry reuses the same id). */
    fun clearCancel(processId: String) {
        synchronized(lock) { pendingCancels.remove(processId) }
    }

    /** Spawn one warm worker in the background (app start). */
    fun warm(context: Context) {
        val app = context.applicationContext
        Thread({
            runCatching {
                DownloadEngine.ensureReady(app)
                acquire(app)?.let { release(it, recycle = false) }
            }
        }, "snapforge-engine-warm").apply { isDaemon = true }.start()
        startReaper()
    }

    /** Kill every worker (engine update, or tests). Next job respawns. */
    fun shutdown() {
        val doomed: List<Worker>
        synchronized(lock) {
            doomed = workers.toList()
            workers.clear()
            notifyLock()
        }
        doomed.forEach { killWorkerTree(it) }
    }

    /**
     * Cancel the job registered under [processId] by killing its
     * worker. Returns false when no warm worker owns it (the caller
     * then tries the cold path's destroyProcessById).
     */
    fun cancel(processId: String): Boolean {
        var doomed: Worker? = null
        synchronized(lock) {
            prunePendingCancelsLocked()
            val worker = workers.firstOrNull { it.currentProcessId == processId }
            if (worker != null) {
                worker.canceled = true
                workers.remove(worker)
                doomed = worker
                notifyLock()
            } else if (jobStates[processId] == JobState.COLD) {
                // Already running cold: caller destroys it by id
                // (and sweeps stray ffmpeg afterwards).
                return false
            } else {
                // v11: job not started yet (worker still spawning /
                // execute not entered). Remember the cancel; execute
                // checks it before starting and aborts. Expiry stops
                // a stale entry cancelling a later retry (retry also
                // calls clearCancel).
                pendingCancels[processId] =
                    System.currentTimeMillis() + PENDING_CANCEL_TTL_MS
                return true
            }
        }
        doomed?.let { killWorkerTree(it) }
        return true
    }

    private const val PENDING_CANCEL_TTL_MS = 60_000L

    /** True (once) if a cancel was remembered for [processId]. */
    private fun consumePendingCancel(processId: String?): Boolean {
        if (processId == null) return false
        synchronized(lock) {
            prunePendingCancelsLocked()
            return pendingCancels.remove(processId) != null
        }
    }

    /**
     * Run [request] on a warm worker, falling back to the cold
     * process path when no worker is available or the worker dies.
     * Throws the same exceptions [YoutubeDL.execute] throws.
     */
    fun execute(
        context: Context,
        request: YoutubeDLRequest,
        processId: String? = null,
        callback: ((Float, Long, String) -> Unit)? = null,
    ): YoutubeDLResponse {
        val app = context.applicationContext
        if (processId != null) {
            synchronized(lock) {
                prunePendingCancelsLocked()
                if (pendingCancels.remove(processId) != null) {
                    throw YoutubeDL.CanceledException()
                }
                jobStates[processId] = JobState.STARTING
            }
        }
        try {
            DownloadEngine.ensureReady(app)
            if (consumePendingCancel(processId)) throw YoutubeDL.CanceledException()
            val acquireStartedAt = System.currentTimeMillis()
            val worker = acquire(app)
            if (worker == null) {
                Log.w(TAG, "no warm worker after " +
                    "${System.currentTimeMillis() - acquireStartedAt} ms; cold fallback")
                if (processId != null) synchronized(lock) {
                    jobStates[processId] = JobState.COLD
                }
                if (consumePendingCancel(processId)) throw YoutubeDL.CanceledException()
                return YoutubeDL.getInstance().execute(request, processId, false, callback)
            }
            // Register ownership BEFORE any work, and honour a cancel
            // that arrived while acquire() was spawning/waiting.
            synchronized(lock) {
                worker.currentProcessId = processId
                worker.canceled = false
                if (processId != null) jobStates[processId] = JobState.WARM
            }
            if (consumePendingCancel(processId)) {
                synchronized(lock) { worker.canceled = true }
                release(worker, recycle = false)
                throw YoutubeDL.CanceledException()
            }
            val startedAt = System.currentTimeMillis()
            try {
                return runJob(worker, app, request, processId, callback, startedAt)
            } catch (e: YoutubeDL.CanceledException) {
                release(worker, recycle = true)
                throw e
            } catch (e: DaemonDied) {
                val wasCanceled = worker.canceled
                release(worker, recycle = true)
                if (wasCanceled || consumePendingCancel(processId)) {
                    throw YoutubeDL.CanceledException()
                }
                Log.w(TAG, "warm worker died (${e.message}); cold fallback")
                // One cold retry: a dead warm worker must never be the
                // reason a link check or download fails. A download that
                // was part-way resumes from its .part file.
                if (processId != null) synchronized(lock) {
                    jobStates[processId] = JobState.COLD
                }
                return YoutubeDL.getInstance().execute(request, processId, false, callback)
            } catch (e: Exception) {
                // yt-dlp-level failure (exit != 0): same as cold path,
                // the worker itself is healthy and stays warm.
                release(worker, recycle = false)
                throw e
            }
        } finally {
            if (processId != null) synchronized(lock) {
                jobStates.remove(processId)
                notifyLock()
            }
        }
    }

    private fun runJob(
        worker: Worker,
        app: Context,
        request: YoutubeDLRequest,
        processId: String?,
        callback: ((Float, Long, String) -> Unit)?,
        startedAt: Long,
    ): YoutubeDLResponse {
        val jobId = UUID.randomUUID().toString()
        // currentProcessId / canceled were set by execute() before
        // runJob; resetting canceled here would lose an early cancel.
        val argv = buildArgv(app, request)
        val payload = JSONObject()
            .put("id", jobId)
            .put("argv", JSONArray(argv))
            .toString()
        try {
            worker.writer.write(payload)
            worker.writer.newLine()
            worker.writer.flush()
        } catch (e: Exception) {
            throw DaemonDied("write to engine daemon failed: ${e.message}")
        }
        while (true) {
            val line = try {
                worker.reader.readLine()
            } catch (e: Exception) {
                throw DaemonDied("read from engine daemon failed: ${e.message}")
            } ?: throw DaemonDied("engine daemon exited mid-job")
            val event = try {
                JSONObject(line)
            } catch (_: Exception) {
                throw DaemonDied("engine daemon sent non-JSON output")
            }
            when (event.optString("type")) {
                "progress" -> {
                    if (event.optString("id") == jobId) {
                        callback?.invoke(
                            event.optDouble("percent", -1.0).toFloat(),
                            event.optLong("eta", -1L),
                            event.optString("line"),
                        )
                    }
                }
                "done" -> {
                    if (event.optString("id") != jobId) continue
                    worker.jobs += 1
                    val exit = event.optInt("exit", 1)
                    val out = event.optString("out")
                    val err = event.optString("err")
                    val elapsed = System.currentTimeMillis() - startedAt
                    if (exit == 0) {
                        Log.i(TAG, "warm job done in $elapsed ms")
                    } else {
                        Log.w(TAG, "warm job exited $exit after $elapsed ms")
                    }
                    release(worker, recycle = worker.jobs >= MAX_JOBS_PER_WORKER)
                    if (exit > 0 && !ignoreErrors(request, out)) {
                        throw YoutubeDLException(err)
                    }
                    return YoutubeDLResponse(
                        argv,
                        exit,
                        System.currentTimeMillis() - startedAt,
                        out,
                        err,
                    )
                }
                "fatal" -> throw DaemonDied(
                    "engine daemon fatal: ${event.optString("error")}"
                )
                else -> Unit // pong / future events: ignore
            }
        }
    }

    /** Same rule youtubedl-android applies to a cold process result. */
    private fun ignoreErrors(request: YoutubeDLRequest, out: String): Boolean =
        request.hasOption("--dump-json") && out.isNotEmpty() &&
            request.hasOption("--ignore-errors")

    /**
     * argv for the daemon: the request's own command plus the options
     * youtubedl-android silently adds on the cold path (QuickJS
     * runtime, FFmpeg location), so warm and cold behave the same.
     * v13: the cache is ON by default (app cacheDir/yt-dlp) instead
     * of the library's --no-cache-dir: with the cache off, YouTube
     * player/nsig data was recomputed through QuickJS on every link
     * check and download, which is slow on a phone. Callers also set
     * --cache-dir explicitly so the cold path gets it too.
     * --ignore-config keeps a stray yt-dlp config in HOME from
     * changing behaviour or costing a filesystem scan per job.
     */
    internal fun cacheOptions(
        hasCacheDir: Boolean,
        hasNoCacheDir: Boolean,
        cachePath: String,
    ): List<String> =
        if (!hasCacheDir && !hasNoCacheDir) listOf("--cache-dir", cachePath)
        else emptyList()

    private fun buildArgv(app: Context, request: YoutubeDLRequest): List<String> {
        val binDir = File(app.applicationInfo.nativeLibraryDir)
        val argv = ArrayList<String>()
        argv += "--ignore-config"
        val cacheDir = File(app.cacheDir, "yt-dlp").apply { mkdirs() }
        argv += cacheOptions(
            request.hasOption("--cache-dir"),
            request.hasOption("--no-cache-dir"),
            cacheDir.absolutePath,
        )
        argv += "--js-runtimes"
        argv += "quickjs:${File(binDir, "libqjs.so").absolutePath}"
        argv += "--ffmpeg-location"
        argv += File(binDir, "libffmpeg.so").absolutePath
        argv += request.buildCommand()
        return argv
    }

    /**
     * Idle alive worker, a freshly spawned one, or null (= go cold).
     * Single-flight (v11): while a spawn (e.g. app-start warm-up) is
     * in progress, wait for that same worker instead of spawning a
     * second Python for the first link check. After it arrives, give
     * the warm-up a short grace to release it before deciding a
     * second worker is really needed for parallelism.
     */
    private fun acquire(app: Context): Worker? {
        var waitedForSpawn = false
        var graceDeadline = 0L
        while (true) {
            var waitAgain = false
            synchronized(lock) {
                workers.removeAll { !it.alive }
                workers.firstOrNull { !it.busy }?.let {
                    it.busy = true
                    it.canceled = false
                    it.currentProcessId = null
                    return it
                }
                if (workers.size >= MAX_WORKERS) return null
                if (spawning > 0) {
                    waitedForSpawn = true
                    try {
                        (lock as java.lang.Object)
                            .wait(HANDSHAKE_TIMEOUT_MS + 5_000L)
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return null
                    }
                    if (graceDeadline == 0L) {
                        graceDeadline = System.currentTimeMillis() + 3_000L
                    }
                    waitAgain = true
                } else if (waitedForSpawn && workers.isEmpty()) {
                    // The spawn we waited for failed; go cold instead
                    // of paying a second spawn attempt right away.
                    return null
                } else if (waitedForSpawn && workers.isNotEmpty() &&
                    System.currentTimeMillis() < graceDeadline
                ) {
                    // Warm-up still holds the worker it just spawned;
                    // wait for its release rather than spawning #2.
                    try {
                        (lock as java.lang.Object).wait(
                            (graceDeadline - System.currentTimeMillis())
                                .coerceAtLeast(1L)
                        )
                    } catch (_: InterruptedException) {
                        Thread.currentThread().interrupt()
                        return null
                    }
                    waitAgain = true
                } else {
                    spawning++
                }
            }
            if (waitAgain) continue
            // Spawn outside the lock: handshake waits for yt-dlp import.
            // spawning is decremented only AFTER the worker is in the
            // list (same critical section), so a waiter never wakes to
            // "spawn finished but no worker" and wrongly goes cold.
            val worker = spawn(app)
            synchronized(lock) {
                spawning--
                if (worker == null) {
                    notifyLock()
                    return null
                }
                if (workers.size >= MAX_WORKERS) {
                    notifyLock()
                    killWorkerTree(worker)
                    return workers.firstOrNull { !it.busy }?.also {
                        it.busy = true
                        it.canceled = false
                        it.currentProcessId = null
                    }
                }
                worker.busy = true
                worker.canceled = false
                workers += worker
                notifyLock()
                return worker
            }
        }
    }

    private fun release(worker: Worker, recycle: Boolean) {
        var doomed = false
        synchronized(lock) {
            worker.busy = false
            worker.currentProcessId = null
            worker.lastUsedAt = System.currentTimeMillis()
            if (recycle || !worker.alive) {
                workers.remove(worker)
                doomed = true
            }
            notifyLock()
        }
        if (doomed) killWorkerTree(worker)
    }

    /**
     * Kill a worker and every descendant (ffmpeg merge / audio
     * conversion children included). Descendants are collected
     * BEFORE the parent dies, because afterwards they are reparented
     * and the tree is lost. No stray-ffmpeg sweep here (v12): this
     * also runs for idle/recycled workers, and a global sweep could
     * kill another job's healthy ffmpeg mid-merge. The sweep stays
     * only in the cancel path (DownloadQueueManager). Needs a phone
     * test: /proc visibility of own children is normal on Android,
     * but OEM builds vary.
     */
    private fun killWorkerTree(worker: Worker) {
        if (worker.pid > 0) {
            descendantsOf(worker.pid).asReversed().forEach { pid ->
                runCatching { android.os.Process.killProcess(pid) }
            }
        }
        runCatching { worker.process.destroy() }
        if (worker.pid > 0) {
            runCatching { android.os.Process.killProcess(worker.pid) }
        }
    }

    /** All descendant pids of [root] from a ppid map (pure, tested). */
    internal fun descendants(root: Int, ppidByPid: Map<Int, Int>): List<Int> {
        val result = ArrayList<Int>()
        val queue = ArrayDeque<Int>()
        queue.add(root)
        val seen = hashSetOf(root)
        while (queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            for ((pid, ppid) in ppidByPid) {
                if (ppid == parent && seen.add(pid)) {
                    result += pid
                    queue.add(pid)
                }
            }
        }
        return result
    }

    private fun descendantsOf(root: Int): List<Int> {
        val ppidByPid = HashMap<Int, Int>()
        val proc = File("/proc")
        val entries = runCatching { proc.listFiles() }.getOrNull().orEmpty()
        for (entry in entries) {
            val pid = entry.name.toIntOrNull() ?: continue
            val stat = runCatching { File(entry, "stat").readText() }.getOrNull()
                ?: continue
            // "pid (comm) state ppid ..." — comm may contain spaces
            // and parentheses, so parse after the last ") ".
            val rest = stat.substringAfterLast(") ", "")
            val fields = rest.split(" ")
            val ppid = fields.getOrNull(1)?.toIntOrNull() ?: continue
            ppidByPid[pid] = ppid
        }
        return descendants(root, ppidByPid)
    }

    /**
     * Sweep ffmpeg processes belonging to this app that survived
     * their Python parent — e.g. cancel during merge, or the cold
     * path's destroyProcessById which only kills Python. Cancel
     * path ONLY (v12): never call this from worker cleanup, or it
     * can kill another job's healthy ffmpeg.
     *
     * Only the executable itself (argv[0]) is matched, never the
     * whole cmdline: cold-path Python runs with
     * `--ffmpeg-location .../libffmpeg.so` in its arguments, so a
     * cmdline-wide match would kill healthy Python downloads.
     */
    fun killStrayFfmpeg() {
        val proc = File("/proc")
        val entries = runCatching { proc.listFiles() }.getOrNull().orEmpty()
        for (entry in entries) {
            val pid = entry.name.toIntOrNull() ?: continue
            if (pid == android.os.Process.myPid()) continue
            val cmdline = runCatching {
                File(entry, "cmdline").readBytes()
                    .toString(Charsets.UTF_8)
            }.getOrNull() ?: continue
            val exe = cmdline.substringBefore('\u0000')
            if (isOwnFfmpegExe(exe)) {
                runCatching { android.os.Process.killProcess(pid) }
            }
        }
    }

    /** True only when [exe] (argv[0]) is this app's ffmpeg binary. */
    internal fun isOwnFfmpegExe(exe: String): Boolean =
        exe.endsWith("/libffmpeg.so") && "com.mosi.snapforge" in exe

    internal data class PythonEnv(
        val ldLibraryPath: String,
        val sslCertFile: String,
        val home: String,
    )

    /**
     * Python paths under youtubedl-android's base dir. Library 0.18.1
     * unpacks Python into <base>/packages/python/usr (packages/python,
     * packages/ffmpeg, packages/aria2c), NOT <base>/python; pointing
     * LD_LIBRARY_PATH / PYTHONHOME at the wrong dir made every warm
     * spawn fail silently on devices (v10-v13 bug).
     */
    internal fun pythonEnv(base: File): PythonEnv {
        val packages = File(base, "packages")
        val pythonDir = File(packages, "python")
        return PythonEnv(
            ldLibraryPath = listOf("python", "ffmpeg", "aria2c")
                .joinToString(":") { File(File(packages, it), "usr/lib").absolutePath },
            sslCertFile = File(pythonDir, "usr/etc/tls/cert.pem").absolutePath,
            home = File(pythonDir, "usr").absolutePath,
        )
    }

    private fun spawn(app: Context): Worker? {
        val spawnStartedAt = System.currentTimeMillis()
        return try {
            val base = File(app.noBackupFilesDir, "youtubedl-android")
            val binDir = File(app.applicationInfo.nativeLibraryDir)
            val pythonBin = File(binDir, "libpython.so")
            val ytdlp = File(File(base, "yt-dlp"), "yt-dlp")
            if (!pythonBin.isFile || !ytdlp.isFile) {
                Log.e(TAG, "spawn aborted: python=${pythonBin.isFile} yt-dlp=${ytdlp.isFile}")
                return null
            }
            val script = installDaemonScript(app, base)
            val builder = ProcessBuilder(
                pythonBin.absolutePath,
                script.absolutePath,
                ytdlp.absolutePath,
            )
            // Exactly the environment youtubedl-android sets for its
            // cold processes (verified against library 0.18.1).
            val py = pythonEnv(base)
            val env = builder.environment()
            env["LD_LIBRARY_PATH"] = py.ldLibraryPath
            env["SSL_CERT_FILE"] = py.sslCertFile
            env["PATH"] = (System.getenv("PATH") ?: "") + ":" + binDir.absolutePath
            env["PYTHONHOME"] = py.home
            env["HOME"] = py.home
            env["TMPDIR"] = app.cacheDir.absolutePath
            env["PYTHONDONTWRITEBYTECODE"] = "1"
            val process = builder.start()
            // Drain stderr so a chatty crash can never block the
            // pipe, and LOG it (v13): silently discarding it hid
            // why a warm worker never came up.
            Thread({
                runCatching {
                    process.errorStream.bufferedReader().forEachLine { line ->
                        if (line.isNotBlank()) {
                            Log.w(TAG, "daemon stderr: ${line.take(300)}")
                        }
                    }
                }
            }, "snapforge-engine-stderr").apply { isDaemon = true }.start()
            val reader = BufferedReader(
                InputStreamReader(process.inputStream, Charsets.UTF_8)
            )
            val writer = BufferedWriter(
                OutputStreamWriter(process.outputStream, Charsets.UTF_8)
            )
            // Handshake: first line must be {"type":"ready",...}.
            val executor = Executors.newSingleThreadExecutor { r ->
                Thread(r, "snapforge-engine-handshake").apply { isDaemon = true }
            }
            val pid: Int = try {
                val first = executor.submit<String?> { reader.readLine() }
                    .get(HANDSHAKE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
                val ready = first?.let { runCatching { JSONObject(it) }.getOrNull() }
                if (ready?.optString("type") != "ready") {
                    Log.e(TAG, "bad handshake after " +
                        "${System.currentTimeMillis() - spawnStartedAt} ms: " +
                        "${first?.take(200)}")
                    runCatching { process.destroy() }
                    return null
                }
                ready.optInt("pid", -1)
            } catch (_: TimeoutException) {
                Log.e(TAG, "handshake timeout ${HANDSHAKE_TIMEOUT_MS} ms; " +
                    "killing worker, jobs go cold (see daemon stderr above)")
                runCatching { process.destroy() }
                return null
            } finally {
                executor.shutdownNow()
            }
            Log.i(TAG, "warm worker ready pid=$pid in " +
                "${System.currentTimeMillis() - spawnStartedAt} ms")
            Worker(process, writer, reader, pid)
        } catch (e: Exception) {
            Log.e(TAG, "spawn failed after " +
                "${System.currentTimeMillis() - spawnStartedAt} ms", e)
            null
        }
    }

    /** Copy assets/engine_daemon.py next to the engine payloads. */
    private fun installDaemonScript(app: Context, base: File): File {
        val dir = File(base, "snapforge").apply { mkdirs() }
        val script = File(dir, "engine_daemon.py")
        val bytes = app.assets.open("engine_daemon.py").use { it.readBytes() }
        if (!script.isFile || script.length() != bytes.size.toLong() ||
            !script.readBytes().contentEquals(bytes)
        ) {
            val temp = File(dir, "engine_daemon.py.tmp")
            temp.writeBytes(bytes)
            if (script.exists()) script.delete()
            if (!temp.renameTo(script)) {
                temp.copyTo(script, overwrite = true)
                temp.delete()
            }
        }
        return script
    }

    /** Kill workers idle too long so warm memory is not held forever. */
    private fun startReaper() {
        if (!reaperStarted.compareAndSet(false, true)) return
        Thread({
            while (true) {
                try {
                    Thread.sleep(60_000L)
                    val now = System.currentTimeMillis()
                    val doomed = ArrayList<Worker>()
                    synchronized(lock) {
                        val iterator = workers.iterator()
                        while (iterator.hasNext()) {
                            val worker = iterator.next()
                            if (!worker.alive ||
                                (!worker.busy && now - worker.lastUsedAt > IDLE_TIMEOUT_MS)
                            ) {
                                doomed += worker
                                iterator.remove()
                            }
                        }
                        if (doomed.isNotEmpty()) notifyLock()
                    }
                    doomed.forEach { killWorkerTree(it) }
                } catch (_: InterruptedException) {
                    return@Thread
                } catch (_: Exception) {
                    // Reaper must never die.
                }
            }
        }, "snapforge-engine-reaper").apply { isDaemon = true }.start()
    }
}
