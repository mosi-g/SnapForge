# SnapForge 3.2.0 — clean-room review notes

## Provenance

- Original reference input: `/storage/emulated/0/Download/SnapTube-7.65.1.76571501.apk`,
  a proprietary, obfuscated APK with advertising/analytics SDKs and a
  bundled site-extractor APK.
- For 3.2.0, at the user's explicit request, that APK was decompiled locally
  with jadx (1.5.7) and inspected **only as a behavioral/UI reference**:
  choose-format sheet layouts and flow, home tab strip and hero search,
  Downloading/Downloaded library sections, and Settings row structure.
- No SnapTube code, layouts, drawables, strings, assets or other proprietary
  material is copied into this repository. All source here remains a
  clean-room implementation in Kotlin + Jetpack Compose; icons are drawn
  from public Material path data via `PathParser` in `ui/LineIcons.kt`.
- The previously documented "no decompilation" step applied to the original
  3.x build; this note records the later authorized reference study.

## What changed in 3.2.0

- **Theme**: SnapTube-like yellow (`#FFC800`) light/dark schemes, updated
  shapes/typography, Persian digit helpers, `values-night` window theme.
- **Home**: tab strip with yellow underline, pastel tile wallpaper and
  wordmark, pill search bar with yellow action circle, bottom tabs
  Download / Library / Settings with active-download badge.
- **Choose-format sheet**: preview header, playlist switch, Video/Audio/
  Picture media cards, exact format rows with icon/title/container badge/
  info/size/check, edit-file-name dialog, Remember my choice switch.
  Picture mode downloads the cover as JPG through the thumbnail preset.
- **File names and history**: `FormatSpec.outputTemplate` sanitizes invalid
  filename characters, trims length and escapes `%` for yt-dlp templates;
  playlists always keep the title/id template. `QueueStore` persists
  `customFileName`; `HistoryStore` persists `sizeBytes` (and derives it
  from the existing file for older entries).
- **Library (Play) tab**: downloading and failed sections with progress,
  ETA/status, cancel/retry/delete; Downloaded header with search, type
  filter dropdown and clear-history confirmation; history rows with square
  thumbnail fallback, 2-line title, type/size metadata, overflow menu
  (open/share/remove from history).
- **Settings**: SnapTube-style sectioned rows using only real features:
  theme dialog, Remember my choice switch, download folder dialog (copy
  path), yt-dlp engine dialog with version/update, history count with clear
  confirmation, share SnapForge, report issue on GitHub, About dialog.
  No fake phone-clean/booster/storage-cleaner entries.

## Security and privacy

- No ads, analytics, crash-reporting or tracking libraries.
- Network access is only used by yt-dlp for metadata/downloads and for
  opening the project's GitHub links from Settings when tapped.
- `usesCleartextTraffic="false"`, backups disabled, links limited to
  `http(s)://`.
- Queue, remembered choice, subscriptions, history and theme are stored
  locally in SharedPreferences; no accounts, sync or cloud.
- Release signing happens only in the checkout-free `sign-and-publish` job;
  the build job has a read-only token and never sees the keystore.
- History deletion removes history entries only; downloaded files remain on
  storage.

## Build/release checks

- JVM unit tests cover preset/exact selection, thumbnail preset and custom
  filename sanitization/escaping (`FormatSpecTest`).
- Five APKs per variant: arm64-v8a, armeabi-v7a, x86, x86_64, universal.
- Per-ABI version code offsets prevent install collisions.
- `versionCode = 5` (3.2.0) yields arm64 code 52, above 3.1.0's 42.
- `extractNativeLibs=true` and `useLegacyPackaging=true` remain required for
  youtubedl-android's native payloads.

## Known limitations

- Downloading depends on yt-dlp maintaining support for the target site;
  users can update the yt-dlp engine from Settings.
- Saves only to public `Downloads/SnapForge`; no custom output directory
  picker yet.
- Search tabs rely on yt-dlp extractors (YouTube, YouTube Music,
  SoundCloud, Dailymotion); other sites work via pasted/shared links.
- Subscriptions are a local follow list with latest-video fetching, not a
  logged-in feed with notifications.
- Thumbnail (Picture) mode downloads only the cover image, not the video.
- History deletion removes the history entry, not the file on disk.
- Users are responsible for respecting copyright and site terms.
