package com.mosi.snapforge.engine

/**
 * Pure mapping from yt-dlp / engine errors to honest Persian messages.
 * Kept free of Android imports so it can be unit tested on the JVM.
 */
object ErrorSupport {

    fun friendly(rawMessage: String?, fallbackName: String = "خطا"): String {
        val lines = rawMessage?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toList()
            .orEmpty()
        // DRM / login walls are often not on the last line, scan them all.
        val whole = lines.joinToString("\n")
        val message = (lines.lastOrNull() ?: fallbackName).take(400)
        return when {
            isDrmError(whole) ->
                "این محتوا با DRM محافظت شده و قابل دانلود نیست؛ " +
                    "SnapForge و yt-dlp نمی‌توانند قفل DRM را باز کنند. " +
                    "فقط می‌توانی آن را در خود سایت/اپ رسمی پخش کنی."
            whole.contains("Sign in to confirm", ignoreCase = true) ||
                whole.contains("login required", ignoreCase = true) ||
                whole.contains("requires authentication", ignoreCase = true) ||
                whole.contains("private video", ignoreCase = true) ->
                "این محتوا نیاز به ورود به حساب دارد. در مرورگر داخلی وارد شو " +
                    "(اگر گوگل ورود داخل WebView را مسدود کرد، از راهنمای مرورگر " +
                    "کوکی را وارد کن) و دوباره تلاش کن."
            message.contains("Requested format is not available", ignoreCase = true) ->
                "فرمت انتخاب‌شده در دسترس نیست؛ لطفاً از فهرست فرمت‌ها گزینه دیگری انتخاب کن یا موتور دانلود را به‌روز کن."
            message.contains("No video formats found", ignoreCase = true) ->
                "فرمت قابل دانلودی برای این لینک پیدا نشد. اگر این محتوا DRM داشته باشد " +
                    "(مثل فیلم‌های پولی/اشتراکی)، دانلود آن ممکن نیست."
            else -> message
        }
    }

    fun isDrmError(text: String): Boolean {
        val lower = text.lowercase()
        return "drm" in lower ||
            "widevine" in lower ||
            "protected content" in lower ||
            "this video is protected" in lower
    }
}
