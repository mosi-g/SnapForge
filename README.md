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

- Paste from clipboard or receive links via Android's share sheet.
- Fetch title, uploader, duration and thumbnail before downloading.
- Download presets:
  - Video: 1080p, 720p, 480p (capped height, merged to MP4)
  - Audio: MP3, M4A, OPUS
  - Best quality, smallest file, subtitles only (SRT, English/Persian)
- Optional full-playlist download.
- Live progress, ETA and cancel button.
- Local download history (open file, delete item, clear all).
- Settings: light/dark/system theme, engine version and one-tap
  yt-dlp engine update.
- Share a link from any app straight into SnapForge.
- No accounts, no analytics, no ads, no tracking. Only local
  SharedPreferences for history and theme.

## Permissions

- `INTERNET` — fetch metadata and media through yt-dlp.
- `WRITE_EXTERNAL_STORAGE` — Android 9 and older only, to create
  `Downloads/SnapForge`.

## Architecture

- `MainActivity` — edge-to-edge Compose host, share-intent handling.
- `engine/FormatSpec` — pure mapping from UI presets to yt-dlp options
  (unit-tested on the JVM).
- `engine/DownloadEngine` — idempotent initialization of the bundled
  Python/yt-dlp/FFmpeg payloads, engine version and updates.
- `ui/MainViewModel` — state machine for fetch, download, history,
  theme and engine update.
- `data/HistoryStore` — JSON history in SharedPreferences.
- `ui/App.kt`, `ui/Theme.kt` — Persian RTL Material 3 screens and theme.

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
راست‌چین است. لینک را بچسبانید یا از برنامه‌های دیگر اشتراک بگذارید،
عنوان و تصویر بندانگشتی را ببینید، فرمت را انتخاب کنید (ویدیو
۱۰۸۰p/۷۲۰p/۴۸۰p، صدای MP3/M4A/OPUS، بهترین کیفیت، کم‌حجم‌ترین یا
فقط زیرنویس) و فایل را در `Downloads/SnapForge` ذخیره کنید. امکان
دانلود پلی‌لیست، نمایش پیشرفت و زمان باقی‌مانده، لغو دانلود، تاریخچه
محلی و به‌روزرسانی موتور yt-dlp وجود دارد. بدون تبلیغات، تحلیل‌گر یا
حساب کاربری.

این پروژه یک بازنویسی تمیز (clean-room) با Kotlin و Jetpack Compose
است و هیچ کدی از اپلیکیشن اختصاصی SnapTube در آن استفاده نشده است.
موتور دانلود از کتابخانه متن‌باز youtubedl-android (yt-dlp + FFmpeg)
استفاده می‌کند. لطفاً فقط محتوایی را دانلود کنید که حق ذخیره‌ی آن را
دارید.
