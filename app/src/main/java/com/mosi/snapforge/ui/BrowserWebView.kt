package com.mosi.snapforge.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.ui.graphics.Color
import com.mosi.snapforge.engine.BrowserSupport
import com.mosi.snapforge.engine.CookieStore

private const val CHROME_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/131.0.0.0 Mobile Safari/537.36"

internal const val CHROME_DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/131.0.0.0 Safari/537.36"

/**
 * Events from the WebView clients back into BrowserScreen state.
 * [onNavigate] returns true when the navigation is consumed by the
 * screen's link gate; [onPageStarted]/[onPageFinished] receive the
 * web URL (null for the native start page / non-web loads).
 */
internal class BrowserClientCallbacks(
    val onPendingDownload: (PendingDownload) -> Unit,
    val onNotice: (String) -> Unit,
    val onNavigate: (String) -> Boolean,
    val onPageStarted: (String?) -> Unit,
    val onPageFinished: (String?, Boolean, Boolean) -> Unit,
    val onProgress: (Int) -> Unit,
    val onLoadError: (String) -> Unit,
)

@SuppressLint("SetJavaScriptEnabled")
internal fun createBrowserWebView(context: Context, pageBackground: Color): WebView {
    CookieManager.getInstance().setAcceptCookie(true)
    return WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.databaseEnabled = true
        settings.loadWithOverviewMode = true
        settings.useWideViewPort = true
        settings.setSupportZoom(true)
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.javaScriptCanOpenWindowsAutomatically = true
        settings.setSupportMultipleWindows(true)
        settings.mediaPlaybackRequiresUserGesture = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.cacheMode = WebSettings.LOAD_DEFAULT
        settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
        settings.safeBrowsingEnabled = true
        settings.setGeolocationEnabled(false)
        settings.loadsImagesAutomatically = true
        settings.textZoom = 100
        // Google blocks sign-in from WebView's default "; wv" UA. Strip
        // the WebView markers so the login page sees a regular Chrome
        // mobile browser, with a fixed fallback for unusual OEM builds.
        // (Best-effort only: Google may still block it — see login help.)
        val defaultUa = settings.userAgentString.orEmpty()
        val cleanedUa = defaultUa.replace("; wv", "").replace(" Version/4.0", "")
        settings.userAgentString = if (cleanedUa.contains("Chrome/")) {
            cleanedUa
        } else {
            CHROME_MOBILE_UA
        }
        setBackgroundColor(
            android.graphics.Color.argb(
                255,
                (pageBackground.red * 255).toInt(),
                (pageBackground.green * 255).toInt(),
                (pageBackground.blue * 255).toInt(),
            )
        )
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
    }
}

private fun webUrlOrNull(url: String?): String? =
    url?.takeIf {
        (it.startsWith("http://") || it.startsWith("https://")) &&
            !it.startsWith("https://snapforge.local/")
    }

/**
 * Installs the download listener and WebView/WebChrome clients.
 * Called once from BrowserScreen's DisposableEffect, so [strings] and
 * the callbacks are the ones captured at first composition — the same
 * capture semantics as when this code lived inline.
 */
@SuppressLint("SetJavaScriptEnabled")
internal fun installBrowserClients(
    webView: WebView,
    context: Context,
    strings: SnapStrings,
    callbacks: BrowserClientCallbacks,
) {
    // Download detection: attachment / direct-file navigations are
    // offered to SnapForge's downloader instead of being lost.
    webView.setDownloadListener { url, _, contentDisposition, _, _ ->
        if (!url.isNullOrBlank() &&
            (url.startsWith("http://") || url.startsWith("https://"))
        ) {
            callbacks.onPendingDownload(
                PendingDownload(
                    url = url,
                    fileName = BrowserSupport.fileNameFromContentDisposition(contentDisposition),
                )
            )
        } else if (!url.isNullOrBlank()) {
            callbacks.onNotice(strings.directDownloadNotPossible)
        }
    }

    webView.webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(
            view: WebView?,
            request: WebResourceRequest?,
        ): Boolean {
            val url = request?.url?.toString() ?: return false
            // http(s) loads here; intent:// and deep links need the
            // confirmation dialog; dangerous schemes are blocked.
            return callbacks.onNavigate(url)
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            callbacks.onPageStarted(webUrlOrNull(url))
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            callbacks.onPageFinished(
                webUrlOrNull(url),
                view?.canGoBack() == true,
                view?.canGoForward() == true,
            )
            CookieStore.flush()
        }

        override fun onReceivedError(
            view: WebView?,
            request: WebResourceRequest?,
            error: WebResourceError?,
        ) {
            super.onReceivedError(view, request, error)
            if (request?.isForMainFrame == true) {
                callbacks.onLoadError(
                    strings.pageLoadFailed(error?.description?.toString())
                )
            }
        }

        override fun onReceivedSslError(
            view: WebView?,
            handler: SslErrorHandler?,
            error: SslError?,
        ) {
            handler?.cancel()
            callbacks.onLoadError(strings.sslFailed)
        }
    }

    webView.webChromeClient = object : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            callbacks.onProgress(newProgress)
        }

        override fun onCreateWindow(
            view: WebView?,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?,
        ): Boolean {
            val message = resultMsg ?: return false
            val transport = message.obj as? WebView.WebViewTransport ?: return false
            val popup = WebView(context)
            popup.settings.javaScriptEnabled = true
            popup.settings.domStorageEnabled = true
            popup.settings.allowFileAccess = false
            popup.settings.allowContentAccess = false
            popup.settings.userAgentString = webView.settings.userAgentString
            popup.layoutDirection = View.LAYOUT_DIRECTION_LTR
            CookieManager.getInstance().setAcceptThirdPartyCookies(popup, true)
            popup.webViewClient = object : WebViewClient() {
                private fun openInMain(url: String?): Boolean {
                    if (url.isNullOrBlank() || url == "about:blank") return false
                    if (!url.startsWith("http://") && !url.startsWith("https://")) {
                        // Popups get the same gate: confirm external
                        // launches, block dangerous schemes.
                        callbacks.onNavigate(url)
                        popup.post { popup.destroy() }
                        return true
                    }
                    webView.post { webView.loadUrl(url) }
                    popup.post { popup.destroy() }
                    return true
                }

                override fun shouldOverrideUrlLoading(
                    v: WebView?,
                    request: WebResourceRequest?,
                ): Boolean = openInMain(request?.url?.toString())

                override fun onPageStarted(v: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(v, url, favicon)
                    openInMain(url)
                }
            }
            transport.webView = popup
            message.sendToTarget()
            return true
        }
    }
}
