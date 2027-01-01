# SnapForge

A clean-room, open-source (GPL-3.0) Android link downloader with a
Persian-first, right-to-left Material 3 UI (dark black/red/gold fiery theme). Paste a video link or share
one from another app, inspect its title/thumbnail, choose a format and
save it to `Downloads/SnapForge`.

> **Why clean-room?** The APK this project was requested from
> (`SnapTube-7.65.1.76571501.apk`) is a proprietary, obfuscated app that
> bundles advertising/analytics SDKs. Its code is not reused here. SnapForge
> is written from scratch in Kotlin + Jetpack Compose and relies on the
> open-source [youtubedl-android](https://github.com/yausername/youtubedl-android)
> wrapper around [yt-dlp](https://github.com/yt-dlp/yt-dlp) and FFmpeg.

## Features

- **Built-in browser**: a real full-screen WebView browser (available from
  the bottom bar, the home header/hero card and Settings). The app opens
  on the home/search tab and the browser opens on a neutral local start
  page — not YouTube. Address bar (URLs or web search), back/forward/
  start/reload controls, desktop-mode toggle, download detection (direct
  file links are offered to the downloader), popup handling, a persistent
  WebView cookie jar and a session status strip. Log in to YouTube (or
  other sites) inside the app; cookies are exported to a private Netscape
  cookie file and passed to yt-dlp with `--cookies` for searches, link
  previews, channel loading and downloads. Google sometimes blocks sign-in
  inside WebView; the in-app login help explains this honestly and offers
  importing a desktop-exported `cookies.txt` (Netscape format) or opening
  the page in the system browser. A **Use for download** button sends the
  current page straight to SnapForge's link preview. "Log out" clears all
  browser cookies. GeckoView was evaluated and not adopted (see
  `REVIEW-SnapForge-v5.md`): roughly +70–100 MB per ABI, no simple cookie
  export for yt-dlp, and much higher build/update complexity.
- **Site tabs** on the home screen: Search (links + YouTube search),
  YouTube, Music (YouTube Music songs), More (SoundCloud, Dailymotion,
  plus any other site by pasted/shared link) and Subs.
- **Local channel subscriptions**: follow a channel from any search
  result or add a channel URL / `@handle`, then browse its latest videos
  from the Subs tab. No account or sync.
- Paste from clipboard or receive links via Android's share sheet; a
  shared link opens the format picker automatically.
- **Fiery dark UI (v5)**: same layout/composition as before, recolored
  black/red/gold with flame-ish asymmetric corners — home header with a
  browser shortcut, pill site tabs, ember tile wallpaper with the
  SnapForge wordmark, pill search bar with a red action button, browser
  call-to-action card, four bottom tabs (Download / Browser / Library /
  Settings) with an active-pill icon and active-download badge, and
  grouped Settings cards. Dark is the default theme for new installs.
- **File sizes always in MB/GB**: format rows show the exact size when
  yt-dlp reports it or an estimated size (`≈`) from bitrate × duration
  (including an audio allowance for video-only DASH streams) — never KB or
  kbps. The download button shows the selected size, and Library history
  sizes also use MB/GB.
- **Exact format sheet**: preview with cover, title, uploader and duration;
  Video / Audio / Picture media cards; exact format rows with resolution,
  FPS, container badge, codecs, MB/GB size pill and selected check; edit
  file name dialog (sanitized and escaped for yt-dlp); playlist switch;
  and a persisted **Remember my choice** switch for the last media
  type/format. Link preview uses `--ignore-no-formats-error` and retries
  once with `--allow-unplayable-formats` when needed, so links that trigger
  yt-dlp's "Requested format is not available" error still open the format
  list instead of failing. When a site exposes no concrete formats, the
  sheet shows a ready-format list (Video 1080p/720p/480p, Audio
  MP3/M4A/OPUS, best, smallest, subtitles, cover JPG). Audio-only,
  video-only (merged with best audio) and video+audio formats are
  supported; Picture downloads the cover image as JPG.
- **Bundled yt-dlp 2026.12.12**: the official yt-dlp release is pinned in
  `app/src/main/res/raw/ytdlp` and installed into private app storage on
  launch, refreshing older extracted engines while preserving a newer
  version fetched from Settings.
- Download presets as quick fallbacks: 1080p/720p/480p video, MP3/M4A/OPUS
  audio, best quality, smallest file, subtitles only (SRT, English/Persian)
  and cover image (JPG).
- Optional full-playlist download (custom file name applies to single
  videos; playlists keep the title/id template).
- **Persistent download queue**: add several items, processed one at a
  time, with per-item progress, ETA, cancel, remove and retry. Queued
  items resume after an app restart; finished items move to Downloaded.
- **Library (Play) tab**: Downloading section with thumbnail, progress and
  ETA; failed items with retry/delete; Downloaded section with search, type
  filter (all/video/audio/image/file), clear-history confirmation and rows
  showing square thumbnail, type + MB/GB file size, and overflow menu
  (open / share / remove from history).
- **Settings**: SnapTube-style grouped cards using only real features —
  theme dialog, Remember my choice switch, built-in browser row with
  YouTube login status, download folder dialog (copy path), yt-dlp engine
  dialog with one-tap update, download history count with clear
  confirmation, share SnapForge, report issue on GitHub and an About
  dialog.
- No analytics, ads, tracking or cloud sync. A site login in the built-in
  browser is optional; its WebView cookies stay in the app's private data
  directory and the generated Netscape cookie file is only passed locally to
  yt-dlp. Queue, subscriptions, history, remembered choice and theme stay
  in local SharedPreferences.

## Permissions

- `INTERNET` — fetch metadata and media through yt-dlp, and load pages in
  the built-in browser (including site login).
- `WRITE_EXTERNAL_STORAGE` — Android 9 and older only, to create
  `Downloads/SnapForge`.

## Architecture

- `MainActivity` — edge-to-edge Compose host, share-intent handling.
- `engine/FormatSpec` — pure mapping from exact formats and presets to
  yt-dlp options, estimated MB/GB sizes, filename sanitization
  (unit-tested on the JVM).
- `engine/SearchEngine` — yt-dlp flat-playlist searches for the site
  tabs, channel listings, optional cookie file support, and JSON parsing.
- `engine/DownloadEngine` — idempotent initialization of the bundled
  Python/yt-dlp/FFmpeg payloads, pinned yt-dlp 2026.12.12 installer,
  engine version and updates; `engine/EngineSupport` — pure release-tag
  comparison (unit-tested on the JVM).
- `engine/BrowserSupport` — pure URL-bar normalization, Netscape cookie
  formatting, cookie-domain collapsing and YouTube-login detection
  (unit-tested on the JVM); `engine/CookieStore` — exports the WebView
  cookie jar to a private file on the main looper and clears it on logout.
- `data/HistoryStore`, `QueueStore`, `SubscriptionStore` — JSON
  persistence in SharedPreferences.
- `ui/MainViewModel` — state machine for site search, subscriptions,
  format sheet, sequential queue worker, history, theme, engine, last
  browser URL and cookie hand-off to yt-dlp.
- `ui/HomeScreen`, `BrowserScreen`, `FormatSheet`, `DownloadsScreen`,
  `SettingsScreen`, `ui/App.kt` — Persian RTL Material 3 screens and
  navigation; `ui/Theme.kt` fiery black/red/gold theme and `ui/LineIcons.kt` outline
  icon set drawn from Material path data.

## Android build

Requirements: JDK 21, Android SDK 36 (CI sets this up automatically).

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease   # R8 minify + shrinkResources on; unsigned unless a signing config is added
```

CI workflows:

- `debug-apk.yml` — runs unit tests and uploads five debug APKs
  (arm64-v8a, armeabi-v7a, x86, x86_64, universal) as artifacts.
- `release-android.yml` — on tag `v*` or manual dispatch, builds
  unsigned APKs in a no-secrets job, then signs and publishes them in a
  separate checkout-free job using the repository's release keystore
  secrets. Produces `SnapForge-<version>-<abi>.apk` plus
  `SHA256SUMS-android.txt`.

Both workflows use per-ABI version code offsets so split APKs never
collide. The native Python, yt-dlp, QuickJS and FFmpeg payloads ship for
all four ABIs.

## License

GPL-3.0. See `LICENSE`. Third-party components:

- [youtubedl-android](https://github.com/yausername/youtubedl-android) — GPL-3.0
- [yt-dlp](https://github.com/yt-dlp/yt-dlp) — Unlicense
  (bundled release `2026.12.12`, SHA-256
  `64dc23fcd1838b1c085d20b4e60c63add7d8847f93348f58f28dc91ddf9a07cf`)
- [FFmpeg](https://ffmpeg.org/) — LGPL/GPL (bundled by youtubedl-android)
- [QuickJS](https://bellard.org/quickjs/) — MIT (bundled by youtubedl-android)

## فارسی

**SnapForge** یک دانلودر لینک متن‌باز با مجوز GPL-3.0 و رابط فارسی
راست‌چین با ظاهر تیره‌ی مشکی/قرمز/طلایی است. در تب‌های جستجو،
یوتیوب، موسیقی، بیشتر و اشتراک‌ها جستجو کنید یا کانال‌ها را دنبال کنید؛
لینک را بچسبانید یا از برنامه‌های دیگر اشتراک بگذارید. تب «مرورگر» یک
مرورگر واقعی داخلی برای ورود به یوتیوب و سایت‌های دیگر است؛ کوکی‌های
نشست به‌صورت محلی نگه داشته می‌شوند و برای دانلود محتوای خصوصی با
yt-dlp استفاده می‌شوند. در پنجره انتخاب فرمت، عنوان و کاور را ببینید،
نوع رسانه (ویدیو، صدا یا تصویر کاور JPG) را انتخاب کنید، فرمت دقیق
(رزولوشن، کدک، حجم به مگابایت/گیگابایت و شناسه فرمت) یا یکی از
پیش‌تنظیم‌ها را برگزینید، در صورت نیاز نام فایل را ویرایش کنید و با کلید
«به خاطر بسپار» انتخاب خود را برای دفعات بعد نگه دارید. اگر yt-dlp خطای
«Requested format is not available» بدهد، برنامه به‌جای نمایش خطا فهرست
فرمت‌های موجود را باز می‌کند و در نبود فرمت دقیق، فهرست کیفیت‌های آماده را
نشان می‌دهد. نسخه yt-dlp همراه برنامه به `2026.12.12` به‌روز شده و در
صورت نیاز به‌طور خودکار جایگزین می‌شود. تب «کتابخانه»
بخش‌های در حال دانلود و دانلودشده‌ها را با پیشرفت، لغو، تلاش دوباره،
جستجو، فیلتر نوع فایل، حذف تاریخچه، باز کردن و اشتراک‌گذاری فایل نشان
می‌دهد. تنظیمات شامل پوسته، مرورگر داخلی، پوشه دانلود، به‌روزرسانی موتور
yt-dlp، اشتراک‌گذاری برنامه، گزارش مشکل و درباره است. بدون تبلیغات یا
تحلیل‌گر؛ ورود به حساب کاملاً اختیاری است و نشست فقط روی دستگاه می‌ماند.

این پروژه یک بازنویسی تمیز (clean-room) با Kotlin و Jetpack Compose
است و هیچ کدی از اپلیکیشن اختصاصی SnapTube در آن استفاده نشده است.
موتور دانلود از کتابخانه متن‌باز youtubedl-android (yt-dlp + FFmpeg)
استفاده می‌کند. لطفاً فقط محتوایی را دانلود کنید که حق ذخیره‌ی آن را
دارید.
