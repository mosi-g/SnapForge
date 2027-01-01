# SnapForge release rules (v5: minify + shrinkResources enabled).
# Conservative on purpose: the app is small, correctness > last KB.

# Keep source file names / line numbers readable in crash reports.
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*,InnerClasses,EnclosingMethod
-renamesourcefileattribute SourceFile

# youtubedl-android parses yt-dlp JSON through Jackson reflection.
# Keep the whole library surface and Jackson databind model handling.
-keep class com.yausername.youtubedl_android.** { *; }
-keep class com.fasterxml.jackson.** { *; }
-keepclassmembers class * {
    @com.fasterxml.jackson.annotation.JsonProperty *;
    @com.fasterxml.jackson.annotation.JsonCreator *;
}
-dontwarn com.fasterxml.jackson.**
-dontwarn com.yausername.youtubedl_android.**

# Coil (image loading) ships consumer rules; keep its reflective bits safe.
-dontwarn coil.**
-keep class coil.** { *; }

# Kotlin / coroutines metadata and enums used via entries/valueOf.
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-dontwarn kotlinx.coroutines.**
-dontwarn org.jetbrains.annotations.**

# AndroidX / Compose ship consumer rules; silence known optional deps.
-dontwarn androidx.**
-dontwarn okio.**
-dontwarn okhttp3.**

# WebView: no @JavascriptInterface bridges are used, but keep any future
# ones and the WebView client classes from being stripped.
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
