# SnapForge v10 review

- Persistent engine: up to 2 long-lived Python workers
  (assets/engine_daemon.py + engine/PersistentEngine.kt) import yt-dlp
  once and run link checks, searches, channel listings and downloads
  as yt_dlp.main(argv) in-process with the same argv the cold
  youtubedl-android path uses (plus its implicit --no-cache-dir,
  --js-runtimes quickjs, --ffmpeg-location, and --ignore-config).
  Environment (LD_LIBRARY_PATH, PYTHONHOME, HOME, SSL_CERT_FILE,
  TMPDIR, PATH) replicated from youtubedl-android 0.18.1 bytecode.
- Fallback: worker spawn/handshake failure, mid-job death or garbage
  output retries the job once cold; both workers busy goes cold
  immediately; cancel kills the owning worker; workers recycle after
  25 jobs, die after 5 min idle; engine update shuts the pool down.
- Host measurement (bundled zipapp, local HTTP file, same probe argv
  as the app): cold probe median 1.198 s, warm probe median 0.105 s
  (first warm job 0.757 s, extractor lazy-load). --version: cold
  ~0.36-0.54 s, warm ~0.003 s. Warm worker RSS ~55 MB on host.
  Real sites add network/extractor time on top; the saved part is
  interpreter startup + yt-dlp import on every job.
- Verified here: daemon protocol end-to-end (ready/progress/done,
  error job then next job OK, real local download with progress
  events, shutdown); PersistentEngine + SearchEngine compile with
  kotlinc against android.jar + youtubedl-android classes.jar.
- Unproven: APK build (Gradle daemon dies in this environment, same
  as v4-v9) and on-device behaviour. Phone test first: first link
  check after opening the app, second link check (should feel much
  faster), a download with progress, cancel from notification, and
  a search while a download runs.
- Honest limits: warm worker holds ~55 MB RAM (host figure) while
  alive; Android killing the app process kills workers too (next
  launch respawns, queue resumes as before); shared in-process state
  is bounded by the 25-job recycle + cold fallback, not eliminated.
- versionName 10.0.0 / versionCode 14. Not pushed to GitHub, per
  owner instruction.
