package com.mosi.snapforge.engine

/**
 * Pure mapping from yt-dlp / engine errors to honest Persian messages,
 * plus the error classification that drives the retry policy.
 * Kept free of Android imports so it can be unit tested on the JVM.
 *
 * Retry policy (v8, balanced in v11): network and login errors are
 * never retried automatically as a whole second probe/download.
 * Downloads/search keep --retries 0; the link-check probe uses
 * --retries 1 / --extractor-retries 1 so one transient VPN hiccup
 * does not fail the check, without turning a dead route into a long
 * hang. The automatic second attempts left in the app are gated:
 * the stale info-json fallback (see [shouldFallbackFromInfoJson])
 * and the --allow-unplayable-formats probe (see
 * [shouldProbeUnplayable]), which fires only for format errors,
 * never for network/login/DRM errors.
 */
object ErrorSupport {

    /** Error classes used by the UI's localized error wording. */
    enum class Kind {
        DRM,
        LOGIN,
        FORMAT_UNAVAILABLE,
        NO_FORMATS,
        RAW,
    }

    /**
     * Classifies a raw yt-dlp/engine error and returns the last non-empty
     * line (or [fallbackName]) as the raw detail. DRM / login walls are
     * often not on the last line, so the whole message is scanned.
     */
    fun classify(
        rawMessage: String?,
        fallbackName: String = "خطا",
    ): Pair<Kind, String> {
        val lines = rawMessage?.lineSequence()
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toList()
            .orEmpty()
        val whole = lines.joinToString("\n")
        val message = (lines.lastOrNull() ?: fallbackName).take(400)
        val kind = when {
            isDrmError(whole) -> Kind.DRM
            isLoginError(whole) -> Kind.LOGIN
            message.contains("Requested format is not available", ignoreCase = true) ->
                Kind.FORMAT_UNAVAILABLE
            message.contains("No video formats found", ignoreCase = true) -> Kind.NO_FORMATS
            else -> Kind.RAW
        }
        return kind to message
    }

    fun friendly(rawMessage: String?, fallbackName: String = "خطا"): String {
        val (kind, message) = classify(rawMessage, fallbackName)
        return when (kind) {
            Kind.DRM ->
                "این محتوا با DRM محافظت شده و قابل دانلود نیست؛ " +
                    "SnapForge و yt-dlp نمی‌توانند قفل DRM را باز کنند. " +
                    "فقط می‌توانی آن را در خود سایت/اپ رسمی پخش کنی."
            Kind.LOGIN ->
                "این محتوا نیاز به ورود به حساب دارد. در مرورگر داخلی وارد شو " +
                    "(اگر گوگل ورود داخل WebView را مسدود کرد، از راهنمای مرورگر " +
                    "کوکی را وارد کن) و دوباره تلاش کن."
            Kind.FORMAT_UNAVAILABLE ->
                "فرمت انتخاب‌شده در دسترس نیست؛ لطفاً از فهرست فرمت‌ها گزینه دیگری انتخاب کن یا موتور دانلود را به‌روز کن."
            Kind.NO_FORMATS ->
                "فرمت قابل دانلودی برای این لینک پیدا نشد. اگر این محتوا DRM داشته باشد " +
                    "(مثل فیلم‌های پولی/اشتراکی)، دانلود آن ممکن نیست."
            Kind.RAW -> message
        }
    }

    fun isDrmError(text: String): Boolean {
        val lower = text.lowercase()
        return "drm" in lower ||
            "widevine" in lower ||
            "protected content" in lower ||
            "this video is protected" in lower
    }

    /**
     * Login / account walls. Retrying these without new cookies can
     * never succeed, so they are a no-retry class. A bare HTTP 403 is
     * deliberately NOT here: on a media URL it usually means an expired
     * signed URL, which the info-json fallback can fix by re-probing.
     */
    fun isLoginError(text: String): Boolean {
        val lower = text.lowercase()
        return "sign in to confirm" in lower ||
            "login required" in lower ||
            "requires authentication" in lower ||
            "authentication required" in lower ||
            "private video" in lower ||
            "this video is private" in lower ||
            "members-only" in lower ||
            "members only" in lower ||
            "join this channel" in lower ||
            "age-restricted" in lower ||
            "confirm your age" in lower ||
            "http error 401" in lower ||
            "401 unauthorized" in lower ||
            "please log in" in lower ||
            "log in to" in lower
    }

    /**
     * Transport-level failures: DNS, connect, TLS, timeouts, resets and
     * gateway 5xx. A no-retry class for the same reason as login: with
     * the route down, yt-dlp's internal retries only stretch one failure
     * into minutes of hanging.
     */
    fun isNetworkError(text: String): Boolean {
        val lower = text.lowercase()
        return "unable to download webpage" in lower ||
            "temporary failure in name resolution" in lower ||
            "name or service not known" in lower ||
            "getaddrinfo failed" in lower ||
            "nodename nor servname" in lower ||
            "network is unreachable" in lower ||
            "connection refused" in lower ||
            "connection reset" in lower ||
            "connection aborted" in lower ||
            "connection timed out" in lower ||
            "timed out" in lower ||
            "timeout" in lower ||
            "urlopen error" in lower ||
            "failed to establish a new connection" in lower ||
            "remotedisconnected" in lower ||
            "remote end closed connection" in lower ||
            "eof occurred" in lower ||
            "ssl" in lower && ("error" in lower || "handshake" in lower || "certificate" in lower) ||
            "http error 502" in lower ||
            "http error 503" in lower ||
            "http error 504" in lower ||
            "502 bad gateway" in lower ||
            "503 service unavailable" in lower ||
            "504 gateway" in lower
    }

    /** Classes that must never be retried automatically. */
    fun isNoRetryError(text: String): Boolean =
        isLoginError(text) || isNetworkError(text) || isDrmError(text)

    /**
     * Format-selection failures: the page loaded, but yt-dlp could
     * not pick/see a usable format. Only these justify a second
     * link-check probe with --allow-unplayable-formats (v11); before,
     * fetchInfo re-probed on ANY error, doubling the wait on weak
     * network / login walls where unplayable formats cannot help.
     */
    fun isFormatError(text: String): Boolean {
        if (isNoRetryError(text)) return false
        val lower = text.lowercase()
        return "requested format is not available" in lower ||
            "no video formats found" in lower ||
            "no formats found" in lower ||
            "format is not available" in lower ||
            "formats are not available" in lower ||
            "unplayable" in lower ||
            "no suitable format" in lower ||
            "requested format not available" in lower
    }

    /** Gate for the --allow-unplayable-formats second probe. */
    fun shouldProbeUnplayable(text: String): Boolean = isFormatError(text)

    /**
     * Whether a failed --load-info-json download may fall back to one
     * fresh probe of the page URL. Only stale-info symptoms qualify
     * (expired signed media URLs, a format that vanished, a corrupt
     * info file); network/login/DRM failures return false so the
     * fallback never becomes a disguised retry of a no-retry class.
     * Note yt-dlp itself already re-tries with the webpage URL for most
     * info-file download errors, so this mainly covers the cases it
     * cannot: unreadable/corrupt JSON and a missing webpage_url.
     */
    fun shouldFallbackFromInfoJson(text: String): Boolean {
        if (isLoginError(text) || isDrmError(text)) return false
        val lower = text.lowercase()
        // yt-dlp already re-probed the webpage URL itself and still
        // failed; a third attempt would be a disguised retry.
        if ("trying with url" in lower) return false
        val stale = "http error 403" in lower ||
            "403 forbidden" in lower ||
            "http error 410" in lower ||
            "410 gone" in lower ||
            "requested format is not available" in lower ||
            "jsondecodeerror" in lower ||
            "expecting value" in lower ||
            "no such file" in lower
        if (stale) return true
        // Anything network-shaped that is not a stale-URL symptom is a
        // no-retry error; unknown errors also fail closed (no fallback).
        return false
    }
}
