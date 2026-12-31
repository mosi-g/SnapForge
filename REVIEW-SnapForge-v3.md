# SnapForge v3 — clean-room review notes

## Provenance

- Requested input: `/storage/emulated/0/Download/SnapTube-7.65.1.76571501.apk`.
- Inspection showed a proprietary, obfuscated APK (`7.65.1.76571501`,
  several dex files, native libraries, advertising/analytics SDKs and a
  bundled site-extractor APK). Its code and resources are **not** copied
  or decompiled into this repository.
- Reference UI screenshots and existing `com.mosi.snapforge` demo builds
  were used only to confirm the intended feature set and visual style.
- All application source in this repository is a clean-room implementation
  written in Kotlin + Jetpack Compose.

## Security and privacy

- No ads, analytics, crash-reporting or tracking libraries.
- Network access is only used by yt-dlp for metadata and downloads.
- `usesCleartextTraffic="false"`, backups disabled.
- Links accepted only when they start with `http://` or `https://`.
- Queue, subscriptions, history and theme are stored locally in
  SharedPreferences; no accounts, sync or cloud.
- Release signing happens only in the checkout-free `sign-and-publish`
  job; the build job has read-only token and never sees the keystore.

## Build/release checks

- JVM unit tests cover preset and exact format selection (`FormatSpecTest`).
- Five APKs per variant: arm64-v8a, armeabi-v7a, x86, x86_64, universal.
- Per-ABI version code offsets prevent install collisions.
- `extractNativeLibs=true` and `useLegacyPackaging=true` are required
  because youtubedl-android executes its bundled binaries from
  `nativeLibraryDir`.

## Known limitations

- Downloading depends on yt-dlp maintaining support for the target site;
  users can update the yt-dlp engine from Settings.
- Saves only to the public `Downloads/SnapForge` folder; no custom output
  directory picker yet.
- Search tabs rely on yt-dlp extractors (YouTube, YouTube Music,
  SoundCloud, Dailymotion); other sites work via pasted/shared links.
- Subscriptions are a local follow list with latest-video fetching, not
  a logged-in feed with notifications.
- Users are responsible for respecting copyright and site terms.
