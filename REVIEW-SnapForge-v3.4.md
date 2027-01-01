# SnapForge 3.4.0 — clean-room review notes

## Provenance

- Original reference input: `/storage/emulated/0/Download/SnapTube-7.65.1.76571501.apk`,
  decompiled locally with jadx only for behavioral/UI reference in 3.2.0.
  No proprietary code, layouts, drawables, strings or assets are reused.
- The user's error screenshot (`Screenshot_2027-01-01-09-48-42-368_com.mosi.snapforge.jpg`)
  showed yt-dlp's "Requested format is not available. Use --list-formats
  for a list of available formats" message.
- 3.4.0 is written from scratch in Kotlin + Jetpack Compose. The bundled
  yt-dlp payload is the official open-source `2026.12.12` release asset
  from `yt-dlp/yt-dlp` (Unlicense), pinned by SHA-256 in
  `app/src/main/res/raw/ytdlp`.

## What changed in 3.4.0

- **Bundled yt-dlp refresh**: the bundled yt-dlp release is now
  `2026.12.12`. `engine/DownloadEngine.kt` installs it from
  `res/raw/ytdlp` before youtubedl-android initializes, records a version
  marker in private SharedPreferences, and updates old extracted binaries.
  If the user already updated yt-dlp to a newer release tag from Settings,
  the installer keeps that binary. `engine/EngineSupport.kt` provides the
  pure release-tag comparison (JVM-tested).
- **Preview resilience**: `MainViewModel.fetchInfo` adds
  `--ignore-no-formats-error` to the preview request. When no concrete
  formats are parsed from the first response, it retries with
  `--allow-unplayable-formats`; if the retry yields formats, they are shown
  and the flag is carried into the queue item and `FormatSpec` options.
- **Format sheet list**: the exact-format rows remain for Video/Audio, while
  the no-concrete-formats fallback is now a clear list of ready format
  options with icons, descriptions and selected state (plus a short note
  explaining why the exact list was unavailable). This replaces the raw
  error screen the user saw when yt-dlp's default format selector failed.
- **Persistent fallback flag**: `QueueItem.allowUnplayable` is serialized in
  `QueueStore` and passed through `processQueueItem` into
  `DownloadSelection.allowUnplayable` and `FormatSpec.optionsForSelection`.
- **Friendly errors**: common yt-dlp format errors are translated to Persian
  before being shown on the home/error card.
- **Version**: `3.4.0` with `versionCode = 7` (arm64 split code 72, above
  3.3.0's 62).

## Security and privacy

- No new permissions, analytics, ads or tracking.
- Bundled yt-dlp binary is extracted to the app's private no-backup files
  directory; downloaded media/cookies behavior is unchanged from 3.3.0.
- No secret values were added to the repository or logs.

## Build/release checks

- JVM unit tests: existing `FormatSpecTest` / `BrowserSupportTest` plus new
  `EngineSupportTest` and unplayable-format option assertions.
- Five APKs per variant: arm64-v8a, armeabi-v7a, x86, x86_64, universal.
- Release signing remains in the checkout-free `sign-and-publish` job.

## Known limitations

- If a site returns no concrete formats even with the retry, only the quick
  format presets are available; those presets depend on yt-dlp's format
  selectors working for the site.
- Formats recovered only via `--allow-unplayable-formats` may still fail to
  download when the site truly protects the stream with DRM; SnapForge now
  surfaces the list and passes the matching flag instead of failing before
  showing options.
- Google may still restrict sign-in inside embedded WebViews on some
  accounts/devices (best-effort, Google-controlled).
