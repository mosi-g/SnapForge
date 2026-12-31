# SnapForge ships with minification disabled; this file is kept for
# future release builds. youtubedl-android parses yt-dlp JSON output
# through Jackson, so keep its model classes if R8 is ever enabled.
-keep class com.yausername.youtubedl_android.mapper.** { *; }
