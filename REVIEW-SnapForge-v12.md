# SnapForge v12 (12.0.0) — اصلاح باگ killStrayFfmpeg

بدون پوش به GitHub؛ فقط زیپ محلی.

باگ v11: `killStrayFfmpeg` هر پروسه‌ای را می‌کشت که در کل خط فرمانش
هم `ffmpeg` بود هم `com.mosi.snapforge`؛ پایتون مسیر سرد با
`--ffmpeg-location .../libffmpeg.so` اجرا می‌شود و با این شرط جور بود.
از `killWorkerTree` هم صدا زده می‌شد، یعنی هنگام بستن worker بیکار
یا بازیافت آن بعد از ۲۵ کار هم sweep اجرا می‌شد و می‌توانست وسط یک
دانلود طولانی، ffmpeg سالمِ همان دانلود را بکشد و merge را خراب کند.

اصلاح‌ها:

1. `killStrayFfmpeg()` از `killWorkerTree` حذف شد. حالا فقط در مسیر
   لغو صدا زده می‌شود: دو صدازننده در `DownloadQueueManager`
   (`cancel(id)` و callback پیشرفت وقتی آیتم لغو شده). بستن worker
   بیکار، بازیافت بعد از ۲۵ کار، reaper و shutdown دیگر sweep
   ندارند؛ فقط درخت خود همان worker کشته می‌شود.
2. فقط خود برنامه‌ی ffmpeg هدف گرفته می‌شود، نه کل خط فرمان:

   ```kotlin
   val exe = cmdline.substringBefore('\u0000')
   if (exe.endsWith("/libffmpeg.so") && "com.mosi.snapforge" in exe) {
       android.os.Process.killProcess(pid)
   }
   ```

   (در کد به‌صورت `isOwnFfmpegExe(exe)` با همان منطق، تا تست‌پذیر باشد.)
   پایتون سرد که ffmpeg فقط در آرگومانش است دیگر کشته نمی‌شود و
   ffmpeg اپ‌های دیگر هم دست نمی‌خورد.

بررسی صدازننده‌ها: در کل سورس فقط همان دو صدازننده‌ی مسیر لغو مانده
و تعریف خود تابع؛ هیچ مسیر دیگری sweep نمی‌کند. صف دانلود هم سریالی
است، پس هنگام لغو ffmpeg دانلود دیگری در حال اجرا نیست.

تست: تست واحد `strayFfmpegMatchesOnlyOwnFfmpegExecutable` اضافه شد
(ffmpeg خود اپ بله، پایتون خود اپ نه، ffmpeg اپ دیگر نه) و همان منطق
با kotlinc روی هاست اجرا و پاس شد. APK اینجا ساخته نشد (Gradle این
محیط می‌میرد)؛ بیلد CI و تست گوشی لازم است، اول: دانلود طولانیِ
merge‌دار + بستن/باز کردن اپ و لغو وسط merge.
