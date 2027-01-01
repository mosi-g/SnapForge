# SnapForge 3.3.0 — clean-room review notes

## Provenance

- Original reference input: `/storage/emulated/0/Download/SnapTube-7.65.1.76571501.apk`,
  decompiled locally with jadx only for behavioral/UI reference in 3.2.0.
  No proprietary code, layouts, drawables, strings or assets are reused.
- 3.3.0 is written from scratch in Kotlin + Jetpack Compose. The built-in
  browser uses Android's platform `WebView`; cookie export uses the public
  `CookieManager` API and yt-dlp's documented Netscape cookie-file format.
  Icons remain Material path data in `ui/LineIcons.kt`.

## What changed in 3.3.0

- **Browser tab**: `ui/BrowserScreen.kt` is a full-screen WebView browser
  with LTR address field (URLs or YouTube search), close, reload,
  back/forward/home controls, loading progress, network/SSL error overlay,
  popup-to-main-window handoff, custom Chrome-mobile user agent, session
  status strip and logout confirmation. The tab hides the app bottom bar;
  closing returns to the previous main tab.
- **Cookie hand-off**: `engine/BrowserSupport.kt` contains pure URL/cookie
  helpers; `engine/CookieStore.kt` snapshots `CookieManager` on the main
  looper for default sites plus the current/target URLs, writes a private
  Netscape file atomically and deletes it on logout. `MainViewModel` passes
  `--cookies <private path>` to `YoutubeDL.getInfo`, every download
  request, and `SearchEngine` searches/channel listings (`--cookies`).
- **Login UX**: session strip detects YouTube auth cookies
  (`SAPISID`, `__Secure-3PSID`, `__Secure-1PSID`, `SID`, `HSID`, `SSID`),
  offers a direct YouTube open button and a log-out dialog that calls
  `CookieManager.removeAllCookies`, flushes, clears WebView cache/history
  and deletes the exported file. Cookies themselves are never logged.
- **Sizes**: `FormatSpec.estimatedSizeBytes` uses reported size, otherwise
  bitrate × duration (video-only adds 128 kbps for audio). `formatBytes`
  now only emits MB/GB (`%.2f GB`, `%.1f MB`, `%.2f MB`), including
  sub-10 MB values. Format row kbps display was removed and replaced with
  an MB/GB size pill (with `≈` for estimates); audio labels no longer show
  kbps; the download button includes the selected estimated size.
- **Refreshed UI**: home header, pill site tabs, browser CTA card, four
  bottom tabs with active-pill icons, grouped Settings cards and browser
  login status row. Existing search, subscriptions, library, format sheet
  and queue behavior are preserved.
- **Tests**: `BrowserSupportTest` covers URL normalization, cookie-domain
  collapsing, header parsing, login-cookie detection and cookie-file output.
  `FormatSpecTest` adds estimated-size cases.

## Security and privacy

- No ads, analytics, crash reporting or tracking libraries.
- Network access remains `INTERNET`; WebView uses HTTPS because
  `usesCleartextTraffic="false"`, backups are disabled and file/content
  access in WebView is disabled.
- Cookies stay in the app's private WebView storage; the generated
  `files/browser_cookies.txt` lives in app-private storage and is passed
  only locally to yt-dlp. `CookieManager.removeAllCookies` plus file
  deletion runs on logout.
- File-browser URLs from the browser are limited to `http(s)`; non-http(s)
  schemes are blocked and SSL errors are cancelled (never bypassed).
- Release signing stays only in the checkout-free `sign-and-publish` job.

## Build/release checks

- JVM unit tests: `FormatSpecTest` (preset/exact selection, thumbnail,
  filename sanitization/escaping, estimated sizes) and
  `BrowserSupportTest` (URL/cookie helpers).
- Five APKs per variant: arm64-v8a, armeabi-v7a, x86, x86_64, universal.
- `versionCode = 6` (3.3.0) yields arm64 code 62, above 3.2.0's 52.
- `extractNativeLibs=true` and `useLegacyPackaging=true` remain required.

## Known limitations

- Google may still block or challenge sign-in inside an embedded WebView
  even with a Chrome-mobile user agent; this is controlled by Google, not
  SnapForge. Sites whose auth cookies live under other domains can be
  reached by visiting/targeting that URL so it is included in the export.
- Signing into the browser is optional; public content works without it.
- Saves only to public `Downloads/SnapForge`; no custom output directory
  picker yet.
- Downloading depends on yt-dlp maintaining support for the target site;
  users can update the engine from Settings.
- Subscriptions remain a local follow list, not a logged-in feed.
