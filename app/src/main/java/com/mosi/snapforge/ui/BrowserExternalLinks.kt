package com.mosi.snapforge.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.mosi.snapforge.engine.BrowserSupport
import com.mosi.snapforge.engine.LinkGuard

/**
 * Gate for every navigation that would leave the WebView: explicit
 * user taps, page-initiated external launches (confirmation dialog)
 * and dangerous schemes (blocked). Extracted from BrowserScreen
 * unchanged; state changes go through the callbacks.
 */
internal class BrowserLinkGate(
    private val context: Context,
    private val strings: SnapStrings,
    private val onNotice: (String) -> Unit,
    private val onPendingDownload: (PendingDownload) -> Unit,
    private val onPendingExternal: (PendingExternal) -> Unit,
) {
    fun openExternal(url: String) {
        // Only for explicit user taps (e.g. "system browser" buttons);
        // page-initiated navigations go through requestExternal instead.
        if (LinkGuard.isDangerousScheme(LinkGuard.schemeOf(url))) {
            onNotice(strings.linkTypeBlocked)
            return
        }
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            onNotice(strings.noAppForLink)
        }
    }

    /**
     * Stages a page-initiated external launch for confirmation. Nothing
     * leaves the WebView until the user taps Open in the dialog, and
     * intent:// URIs are rebuilt from scratch: only ACTION_VIEW + data +
     * optional package survive; component, selector, extras and grant
     * flags from the page are dropped.
     */
    fun requestExternal(url: String) {
        val scheme = LinkGuard.schemeOf(url)
        if (scheme == null || LinkGuard.isDangerousScheme(scheme)) {
            onNotice(strings.linkTypeBlocked)
            return
        }
        if (scheme != "intent") {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addCategory(Intent.CATEGORY_BROWSABLE)
            onPendingExternal(
                PendingExternal(
                    display = url.take(300),
                    intent = intent,
                    fallbackUrl = null,
                )
            )
            return
        }
        val parsed = runCatching { Intent.parseUri(url, Intent.URI_INTENT_SCHEME) }
            .getOrNull()
        if (parsed == null ||
            (parsed.action != null && parsed.action != Intent.ACTION_VIEW)
        ) {
            onNotice(strings.externalLinkInvalid)
            return
        }
        val dataScheme = parsed.data?.scheme?.lowercase()
        if (dataScheme != null && LinkGuard.isDangerousScheme(dataScheme)) {
            onNotice(strings.linkTypeBlocked)
            return
        }
        if (parsed.data == null && parsed.`package`.isNullOrBlank()) {
            onNotice(strings.externalLinkInvalid)
            return
        }
        val fallback = parsed.getStringExtra("browser_fallback_url")
            ?.takeIf {
                (it.startsWith("http://") || it.startsWith("https://")) &&
                    !LinkGuard.isPrivateOrLocalUrl(it)
            }
        val sanitized = Intent(Intent.ACTION_VIEW, parsed.data)
            .addCategory(Intent.CATEGORY_BROWSABLE)
        parsed.`package`?.takeIf { it.isNotBlank() }?.let { sanitized.setPackage(it) }
        val target = parsed.`package`?.takeIf { it.isNotBlank() }
            ?: parsed.dataString
            ?: url
        onPendingExternal(
            PendingExternal(
                display = target.take(300),
                intent = sanitized,
                fallbackUrl = fallback,
            )
        )
    }

    /**
     * Single gate for every WebView navigation (main frame and popups).
     * Returns true when the navigation is consumed here.
     */
    fun handleNavigation(url: String?): Boolean {
        if (url.isNullOrBlank()) return true
        return when (LinkGuard.navigationFor(url)) {
            LinkGuard.Navigation.LOAD_IN_WEBVIEW -> {
                val scheme = LinkGuard.schemeOf(url)
                if ((scheme == "http" || scheme == "https") &&
                    BrowserSupport.looksLikeDownloadUrl(url)
                ) {
                    onPendingDownload(PendingDownload(url, null))
                    true
                } else {
                    false
                }
            }
            LinkGuard.Navigation.CONFIRM_EXTERNAL -> {
                requestExternal(url)
                true
            }
            LinkGuard.Navigation.BLOCK -> {
                onNotice(
                    if (LinkGuard.schemeOf(url) == "blob" ||
                        LinkGuard.schemeOf(url) == "data"
                    ) {
                        strings.blobDownloadNotPossible
                    } else {
                        strings.linkTypeBlocked
                    }
                )
                true
            }
        }
    }

}
