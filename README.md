# SnapForge

A clean-room, open-source (GPL-3.0) Android link downloader with a
Persian-first, right-to-left Material 3 UI. Paste a video link or share
one from another app, inspect its title/thumbnail, choose a format and
save it to `Downloads/SnapForge`.

> **Why clean-room?** The APK this project was requested from
> (`SnapTube-7.65.1.76571501.apk`) is a proprietary, obfuscated app that
> bundles advertising/analytics SDKs. Its code is not reused here. SnapForge
> is written from scratch in Kotlin + Jetpack Compose and relies on the
> open-source [youtubedl-android](https://github.com/yausername/youtubedl-android)
> wrapper around [yt-dlp](https://github.com/yt-dlp/yt-dlp) and FFmpeg.

## Features

- **Site tabs** on the home screen: Search (links + YouTube search),
  YouTube, Music (YouTube Music songs), More (SoundCloud, Dailymotion,
  plus any other site by pasted/shared link) and Subs.
- **Local channel subscriptions**: follow a channel from any search
  result or add a channel URL / `@handle`, then browse its latest videos
  from the Subs tab. No account or sync.
- Paste from clipboard or receive links via Android's share sheet; a
  shared link opens the format picker automatically.
- **SnapTube-style UI**: yellow accent theme, home tab strip with active
  underline, pastel tile wallpaper with the SnapForge wordmark, rounded
  pill search bar with a yellow action button, and bottom tabs
  Download / Library / Settings with an active-download badge.
- **Exact format sheet**: preview with cover, title, uploader and duration;
  Video / Audio / Picture media cards; exact format rows with resolution,
  FPS, container badge, codecs, approximate size and selected check; edit
  file name dialog (sanitized and escaped for yt-dlp); playlist switch;
  and a persisted **Remember my choice** switch for the last media
  type/format. Falls back to quick presets (including Thumbnail JPG) when a
  site exposes no format list. Audio-only, video-only (merged with best
  audio) and video+audio formats are supported; Picture downloads the cover
  image as JPG.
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
  showing square thumbnail, type + file size, and overflow menu
  (open / share / remove from history).
- **Settings**: SnapTube-style sectioned rows using only real features —
  theme dialog, Remember my choice switch, download folder dialog (copy
  path), yt-dlp engine dialog with one-tap update, download history count
  with clear confirmation, share SnapForge, report issue on GitHub and an
  About dialog.
- No accounts, no analytics, no ads, no tracking. Only local
  SharedPreferences for queue, subscriptions, history, remembered choice
  and theme.

## Permissions

- `INTERNET` — fetch metadata and media through yt-dlp.
- `WRITE_EXTERNAL_STORAGE` — Android 9 and older only, to create
  `Downloads/SnapForge`.

## Architecture

- `MainActivity` — edge-to-edge Compose host, share-intent handling.
- `engine/FormatSpec` — pure mapping from exact formats and presets to
  yt-dlp options (unit-tested on the JVM).
- `engine/SearchEngine` — yt-dlp flat-playlist searches for the site
  tabs, channel listings, and JSON parsing.
- `engine/DownloadEngine` — idempotent initialization of the bundled
  Python/yt-dlp/FFmpeg payloads, engine version and updates.
- `data/HistoryStore`, `QueueStore`, `SubscriptionStore` — JSON
  persistence in SharedPreferences.
- `ui/MainViewModel` — state machine for site search, subscriptions,
  format sheet, sequential queue worker, history, theme and engine.
- `ui/HomeScreen`, `FormatSheet`, `DownloadsScreen`, `SettingsScreen`,
  `ui/App.kt` — Persian RTL Material 3 screens and navigation; `ui/Theme.kt`
  yellow theme and `ui/LineIcons.kt` outline icon set drawn from Material
  path data.

## Android build

Requirements: JDK 21, Android SDK 36 (CI sets this up automatically).

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease   # unsigned unless a signing config is added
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
- [FFmpeg](https://ffmpeg.org/) — LGPL/GPL (bundled by youtubedl-android)
- [QuickJS](https://bellard.org/quickjs/) — MIT (bundled by youtubedl-android)

## فارسی

**SnapForge** یک دانلودر لینک متن‌باز با مجوز GPL-3.0 و رابط فارسی
راست‌چین با ظاهر زرد الهام‌گرفته از SnapTube است. در تب‌های جستجو،
یوتیوب، موسیقی، بیشتر و اشتراک‌ها جستجو کنید یا کانال‌ها را دنبال کنید؛
لینک را بچسبانید یا از برنامه‌های دیگر اشتراک بگذارید. در پنجره انتخاب
فرمت، عنوان و کاور را ببینید، نوع رسانه (ویدیو، صدا یا تصویر کاور JPG)
را انتخاب کنید، فرمت دقیق (رزولوشن، کدک، حجم تقریبی و شناسه فرمت) یا
یکی از پیش‌تنظیم‌ها را برگزینید، در صورت نیاز نام فایل را ویرایش کنید و
با کلید «به خاطر بسپار» انتخاب خود را برای دفعات بعد نگه دارید. تب
«کتابخانه» بخش‌های در حال دانلود و دانلودشده‌ها را با پیشرفت، لغو، تلاش
دوباره، جستجو، فیلتر نوع فایل، حذف تاریخچه، باز کردن و اشتراک‌گذاری فایل
نشان می‌دهد. تنظیمات شامل پوسته، پوشه دانلود، به‌روزرسانی موتور yt-dlp،
اشتراک‌گذاری برنامه، گزارش مشکل و درباره است. بدون تبلیغات، تحلیل‌گر یا
حساب کاربری.

این پروژه یک بازنویسی تمیز (clean-room) با Kotlin و Jetpack Compose
است و هیچ کدی از اپلیکیشن اختصاصی SnapTube در آن استفاده نشده است.
موتور دانلود از کتابخانه متن‌باز youtubedl-android (yt-dlp + FFmpeg)
استفاده می‌کند. لطفاً فقط محتوایی را دانلود کنید که حق ذخیره‌ی آن را
دارید.
