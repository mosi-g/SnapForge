package com.mosi.snapforge.ui

import com.mosi.snapforge.data.AppLanguage
import com.mosi.snapforge.engine.ErrorSupport

/** Parameterized FA/EN strings; static strings live in Strings.kt. */

internal val SnapStrings.isEn: Boolean get() = language == AppLanguage.EN

/** Number in the active language's digits. */
fun SnapStrings.num(n: Number): String =
    if (isEn) {
        if (n is Double && n % 1.0 == 0.0) n.toLong().toString() else n.toString()
    } else {
        faNum(n)
    }

/** Digits inside an already-formatted string, in the active language. */
fun SnapStrings.digits(input: String): String = if (isEn) input else faDigits(input)

fun SnapStrings.percent(n: Number): String =
    if (isEn) "${num(n)}%" else "${num(n)}٪"

fun SnapStrings.formatsCount(count: Int): String =
    if (isEn) "${num(count)} formats" else "${num(count)} فرمت"

fun SnapStrings.optionsCount(count: Int): String =
    if (isEn) "${num(count)} options" else "${num(count)} گزینه"

fun SnapStrings.resultsCount(count: Int): String =
    if (isEn) "${num(count)} results" else "${num(count)} نتیجه"

fun SnapStrings.itemsCount(count: Int): String =
    if (isEn) "${num(count)} items" else "${num(count)} مورد"

fun SnapStrings.downloadingCount(count: Int): String =
    if (isEn) "Downloading (${num(count)})" else "در حال دانلود (${num(count)})"

fun SnapStrings.failedCount(count: Int): String =
    if (isEn) "Failed (${num(count)})" else "ناموفق (${num(count)})"

fun SnapStrings.clearHistoryBody(count: Int): String =
    if (isEn) {
        "Clear all ${num(count)} items from the download history? " +
            "Files saved on storage are not deleted."
    } else {
        "همه ${num(count)} مورد از تاریخچه دانلود پاک شود؟ " +
            "فایل‌های ذخیره‌شده روی حافظه حذف نمی‌شوند."
    }

fun SnapStrings.cookiesImported(count: Int): String =
    if (isEn) {
        "${num(count)} cookies imported. Now reload the page."
    } else {
        "${num(count)} کوکی وارد شد. حالا صفحه را دوباره بارگذاری کن."
    }

fun SnapStrings.pageLoadFailed(description: String?): String =
    if (isEn) {
        "The page failed to load: ${description ?: networkError}"
    } else {
        "بارگذاری صفحه ناموفق بود: ${description ?: networkError}"
    }

fun SnapStrings.durationText(label: String): String =
    if (isEn) "Duration: ${digits(label)}" else "مدت: ${digits(label)}"

fun SnapStrings.downloadWithSize(size: String): String = "$tabDownload • $size"

fun SnapStrings.downloadingWithEta(etaSeconds: Long): String =
    if (isEn) {
        "Downloading • ${num(etaSeconds)} seconds"
    } else {
        "در حال دانلود • ${num(etaSeconds)} ثانیه"
    }

fun SnapStrings.progressWithEta(percentText: String, etaSeconds: Long): String =
    if (isEn) {
        "$percentText — time remaining: ${num(etaSeconds)} seconds"
    } else {
        "$percentText — زمان باقی‌مانده: ${num(etaSeconds)} ثانیه"
    }

fun SnapStrings.downloadingBanner(formatLabel: String, queuedExtra: Int): String {
    val base = if (isEn) "Downloading • $formatLabel" else "در حال دانلود • $formatLabel"
    return if (queuedExtra > 0) {
        base + if (isEn) " • ${num(queuedExtra)} in queue" else " • ${num(queuedExtra)} در صف"
    } else {
        base
    }
}

fun SnapStrings.queuedBanner(count: Int): String =
    if (isEn) "In the download queue: ${num(count)} items"
    else "در صف دانلود: ${num(count)} مورد"

fun SnapStrings.latestVideos(title: String): String =
    if (isEn) "Latest videos from $title" else "آخرین ویدیوهای $title"

fun SnapStrings.searchInSite(siteLabel: String): String =
    if (isEn) "Search $siteLabel" else "جستجو در $siteLabel"

fun SnapStrings.versionLabel(version: String): String =
    if (isEn) "Version ${digits(version)}" else "نسخه ${digits(version)}"

fun SnapStrings.engineVersionLabel(value: String): String =
    if (isEn) "Version: $value" else "نسخه: $value"

fun SnapStrings.aboutVersion(version: String): String =
    if (isEn) {
        "Version ${digits(version)} — an open-source downloader built with Kotlin and Jetpack Compose."
    } else {
        "نسخه ${digits(version)} — دانلودر متن‌باز با Kotlin و Jetpack Compose."
    }

fun SnapStrings.shareSnapForgeText(url: String): String =
    if (isEn) "SnapForge — a clean-room open-source downloader for Android:\n$url"
    else "SnapForge — دانلودر متن‌باز و تمیز برای اندروید:\n$url"

fun SnapStrings.addedToQueue(label: String): String =
    if (isEn) "Added to the download queue: $label" else "به صف دانلود اضافه شد: $label"

fun SnapStrings.downloadComplete(name: String): String =
    if (isEn) "Download complete: $name" else "دانلود کامل شد: $name"

/** "<what> failed: <detail>" messages from the view model. */
fun SnapStrings.enginePrepareFailed(detail: String): String =
    if (isEn) "Preparing the download engine failed: $detail"
    else "آماده‌سازی موتور دانلود ناموفق بود: $detail"

fun SnapStrings.searchFailed(detail: String): String =
    if (isEn) "Search failed: $detail" else "جستجو ناموفق بود: $detail"

fun SnapStrings.linkCheckFailed(detail: String): String =
    if (isEn) "Checking the link failed: $detail" else "بررسی لینک ناموفق بود: $detail"

fun SnapStrings.channelVideosFailed(detail: String): String =
    if (isEn) "Loading channel videos failed: $detail"
    else "دریافت ویدیوهای کانال ناموفق بود: $detail"

fun SnapStrings.downloadFailed(detail: String): String =
    if (isEn) "Download failed: $detail" else "دانلود ناموفق بود: $detail"

fun SnapStrings.engineUpdateFailed(detail: String): String =
    if (isEn) "Updating the engine failed: $detail"
    else "به‌روزرسانی موتور ناموفق بود: $detail"

fun SnapStrings.createFolderFailed(path: String): String =
    if (isEn) "Creating the download folder failed: $path"
    else "ساخت پوشه دانلود ناموفق بود: $path"

/**
 * Localized version of [ErrorSupport.friendly]: the engine classifies the
 * error, the wording comes from here. Unknown errors pass through raw.
 */
fun SnapStrings.friendlyError(rawMessage: String?, fallbackName: String): String {
    val (kind, raw) = ErrorSupport.classify(rawMessage, fallbackName)
    return when (kind) {
        ErrorSupport.Kind.DRM -> errDrm
        ErrorSupport.Kind.LOGIN -> errLogin
        ErrorSupport.Kind.FORMAT_UNAVAILABLE -> errFormatUnavailable
        ErrorSupport.Kind.NO_FORMATS -> errNoFormats
        ErrorSupport.Kind.RAW -> raw
    }
}
