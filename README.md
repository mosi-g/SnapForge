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
- **Exact format picker**: fetch title, uploader, duration and thumbnail,
  then pick a concrete yt-dlp format (video + audio, video-only merged
  with best audio, or audio-only) with resolution, FPS, container,
  codecs, approximate size and format ID. Filters for All / Video /
  Audio. Falls back to quick presets when a site exposes no format list.
- Download presets as quick fallbacks: 1080p/720p/480p video, MP3/M4A/OPUS
  audio, best quality, smallest file, subtitles only (SRT, English/Persian).
- Optional full-playlist download.
- **Persistent download queue**: add several items, processed one at a
  time, with per-item progress, ETA, cancel, remove and retry. Queued
  items resume after an app restart; finished items move to Downloaded.
- Local download history (open file, delete item, clear all).
- Settings: light/dark/system theme, engine version and one-tap
  yt-dlp engine update.
- No accounts, no analytics, no ads, no tracking. Only local
  SharedPreferences for queue, subscriptions, history and theme.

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
  `ui/App.kt` — Persian RTL Material 3 screens and navigation.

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
راست‌چین است. در تب‌های جستجو، یوتیوب، موسیقی، بیشتر و اشتراک‌ها
جستجو کنید یا کانال‌ها را دنبال کنید؛ لینک را بچسبانید یا از
برنامه‌های دیگر اشتراک بگذارید. عنوان و تصویر بندانگشتی را ببینید،
فرمت دقیق (ویدیو + صدا، ویدیو با بهترین صدا یا فقط صدا با کیفیت،
کدک، حجم تقریبی و شناسه فرمت) یا یکی از پیش‌تنظیم‌ها (۱۰۸۰p/۷۲۰p/۴۸۰p،
MP3/M4A/OPUS، بهترین کیفیت، کم‌حجم‌ترین یا فقط زیرنویس) را انتخاب
کنید و به صف دانلود متوالی اضافه کنید. صف پس از بستن برنامه ادامه
پیدا می‌کند و هر مورد پیشرفت، زمان باقی‌مانده، لغو و تلاش دوباره دارد.
امکان دانلود پلی‌لیست، تاریخچه محلی، باز کردن فایل‌ها و به‌روزرسانی
موتور yt-dlp وجود دارد. بدون تبلیغات، تحلیل‌گر یا حساب کاربری.

این پروژه یک بازنویسی تمیز (clean-room) با Kotlin و Jetpack Compose
است و هیچ کدی از اپلیکیشن اختصاصی SnapTube در آن استفاده نشده است.
موتور دانلود از کتابخانه متن‌باز youtubedl-android (yt-dlp + FFmpeg)
استفاده می‌کند. لطفاً فقط محتوایی را دانلود کنید که حق ذخیره‌ی آن را
دارید.
