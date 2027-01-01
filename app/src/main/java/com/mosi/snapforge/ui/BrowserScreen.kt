package com.mosi.snapforge.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.net.http.SslError
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.mosi.snapforge.engine.BrowserSupport
import com.mosi.snapforge.engine.CookieStore

private const val CHROME_MOBILE_UA =
    "Mozilla/5.0 (Linux; Android 10; K) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/131.0.0.0 Mobile Safari/537.36"

private const val CHROME_DESKTOP_UA =
    "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/131.0.0.0 Safari/537.36"

/** Neutral local start page (v5): the browser no longer opens on YouTube. */
private const val START_PAGE_HTML = """
<!DOCTYPE html><html dir="rtl" lang="fa"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<style>
body{background:#070203;color:#FFF1E6;font-family:sans-serif;margin:0;padding:32px 20px;text-align:center}
h1{color:#FFC53D;font-size:30px;margin:8px 0 4px}
p{color:#C9A79B;font-size:14px;line-height:1.9}
a{display:block;margin:12px auto;max-width:340px;padding:15px;border-radius:20px 8px 20px 8px;
background:#1A0A0C;color:#FFF1E6;text-decoration:none;font-size:16px;border:1px solid #5A2A2E}
a b{color:#FF5A4D}
</style></head><body>
<h1>SnapForge</h1>
<p>نشانی سایت یا عبارت جستجو را بالا وارد کن،<br>یا یکی از این‌ها را باز کن:</p>
<a href="https://m.youtube.com/"><b>●</b> یوتیوب</a>
<a href="https://music.youtube.com/"><b>●</b> یوتیوب موزیک</a>
<a href="https://soundcloud.com/"><b>●</b> ساندکلاد</a>
<a href="https://www.dailymotion.com/"><b>●</b> دیلی‌موشن</a>
<a href="https://www.google.com/"><b>●</b> گوگل</a>
<p>بعد از باز شدن ویدیو، دکمه‌ی «استفاده برای دانلود» پایین صفحه را بزن.</p>
</body></html>
"""

private data class PendingDownload(val url: String, val fileName: String?)

/**
 * Full-screen in-app browser (WebView; see REVIEW-SnapForge-v5.md for why
 * GeckoView was not adopted). Its cookie jar keeps site logins across
 * restarts; CookieStore converts those cookies into a private Netscape
 * file that yt-dlp uses for authenticated metadata/downloads.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BrowserScreen(
    initialUrl: String,
    onClose: () -> Unit,
    onUseLink: (String) -> Unit,
    onUrlChanged: (String) -> Unit,
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val startOnWeb = remember {
        initialUrl.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }
    var address by remember { mutableStateOf(startOnWeb ?: "") }
    var currentUrl by remember { mutableStateOf(startOnWeb ?: BrowserSupport.START_URL) }
    var loading by remember { mutableStateOf(startOnWeb != null) }
    var progress by remember { mutableStateOf(5) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(CookieStore.hasYouTubeLogin(context)) }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showLoginHelp by remember { mutableStateOf(false) }
    var pendingDownload by remember { mutableStateOf<PendingDownload?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var desktopMode by rememberSaveable { mutableStateOf(false) }
    val latestOnUrlChanged = rememberUpdatedState(onUrlChanged)

    val webView = remember(context) {
        CookieManager.getInstance().setAcceptCookie(true)
        WebView(context).apply {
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
            setBackgroundColor(0xFF070203.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        }
    }
    val mobileUa = remember(webView) { webView.settings.userAgentString }

    fun openExternal(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }.onFailure {
            notice = "برنامه‌ای برای باز کردن این لینک پیدا نشد."
        }
    }

    fun loadStartPage() {
        currentUrl = BrowserSupport.START_URL
        address = ""
        editing = false
        errorMessage = null
        loading = false
        latestOnUrlChanged.value(BrowserSupport.START_URL)
        focusManager.clearFocus()
        webView.loadDataWithBaseURL(
            "https://snapforge.local/",
            START_PAGE_HTML,
            "text/html",
            "UTF-8",
            null,
        )
    }

    fun loadUrl(raw: String) {
        val target = BrowserSupport.normalizeBrowserInput(raw)
        if (target == BrowserSupport.START_URL) {
            loadStartPage()
            return
        }
        address = target
        editing = false
        errorMessage = null
        focusManager.clearFocus()
        webView.loadUrl(target)
    }

    fun setDesktopMode(enabled: Boolean) {
        desktopMode = enabled
        webView.settings.userAgentString = if (enabled) CHROME_DESKTOP_UA else mobileUa
        webView.settings.loadWithOverviewMode = true
        webView.settings.useWideViewPort = true
        if (currentUrl == BrowserSupport.START_URL) loadStartPage() else webView.reload()
    }

    val cookieImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val text = runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
        }.getOrNull()
        val count = if (text.isNullOrBlank()) 0 else CookieStore.importNetscape(text)
        notice = if (count > 0) {
            "${faNum(count)} کوکی وارد شد. حالا صفحه را دوباره بارگذاری کن."
        } else {
            "کوکی قابل استفاده‌ای در این فایل پیدا نشد. فایل باید cookies.txt با قالب Netscape باشد."
        }
        loggedIn = CookieStore.hasYouTubeLogin(context)
        showLoginHelp = false
    }

    BackHandler {
        if (webView.canGoBack()) webView.goBack() else onClose()
    }

    DisposableEffect(webView) {
        // Download detection: attachment / direct-file navigations are
        // offered to SnapForge's downloader instead of being lost.
        webView.setDownloadListener { url, _, contentDisposition, _, _ ->
            if (!url.isNullOrBlank() &&
                (url.startsWith("http://") || url.startsWith("https://"))
            ) {
                pendingDownload = PendingDownload(
                    url = url,
                    fileName = BrowserSupport.fileNameFromContentDisposition(contentDisposition),
                )
            } else if (!url.isNullOrBlank()) {
                notice = "دانلود مستقیم این نوع لینک ممکن نیست؛ از دکمه‌ی «استفاده برای دانلود» روی صفحه‌ی اصلی استفاده کن."
            }
        }

        val client = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val url = request?.url?.toString() ?: return false
                val scheme = request.url.scheme?.lowercase()
                return when {
                    scheme == "http" || scheme == "https" -> {
                        if (BrowserSupport.looksLikeDownloadUrl(url)) {
                            pendingDownload = PendingDownload(url, null)
                            true
                        } else {
                            false
                        }
                    }
                    scheme == "blob" || scheme == "data" -> {
                        notice = "دانلود مستقیم این نوع لینک (blob) ممکن نیست؛ از دکمه‌ی «استفاده برای دانلود» روی صفحه‌ی اصلی استفاده کن."
                        true
                    }
                    scheme == "intent" -> {
                        runCatching {
                            val intent = Intent.parseUri(url, Intent.URI_INTENT_SCHEME)
                            intent.addCategory(Intent.CATEGORY_BROWSABLE)
                            intent.component = null
                            context.startActivity(intent)
                        }.onFailure { notice = "این لینک در برنامه‌ی دیگری باز نشد." }
                        true
                    }
                    else -> {
                        // tel:, mailto:, market:, app deep links, ...
                        openExternal(url)
                        true
                    }
                }
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank() &&
                    (url.startsWith("http://") || url.startsWith("https://")) &&
                    !url.startsWith("https://snapforge.local/")
                ) {
                    currentUrl = url
                    if (!editing) address = url
                    latestOnUrlChanged.value(url)
                }
                loading = true
                progress = 5
                errorMessage = null
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                loading = false
                progress = 100
                if (!url.isNullOrBlank() &&
                    (url.startsWith("http://") || url.startsWith("https://")) &&
                    !url.startsWith("https://snapforge.local/")
                ) {
                    currentUrl = url
                    if (!editing) address = url
                    latestOnUrlChanged.value(url)
                }
                canGoBack = view?.canGoBack() == true
                canGoForward = view?.canGoForward() == true
                loggedIn = CookieStore.hasYouTubeLogin(context)
                CookieStore.flush()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    loading = false
                    errorMessage = "بارگذاری صفحه ناموفق بود: ${error?.description ?: "خطای شبکه"}"
                }
            }

            override fun onReceivedSslError(
                view: WebView?,
                handler: SslErrorHandler?,
                error: SslError?,
            ) {
                handler?.cancel()
                loading = false
                errorMessage = "اتصال امن این صفحه برقرار نشد."
            }
        }

        val chrome = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress = newProgress
                if (newProgress >= 100) loading = false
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
                        if (!url.startsWith("http://") && !url.startsWith("https://")) return true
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

        webView.webViewClient = client
        webView.webChromeClient = chrome
        if (webView.url == null) {
            if (startOnWeb != null) webView.loadUrl(startOnWeb) else loadStartPage()
        }

        onDispose {
            CookieStore.flush()
            webView.stopLoading()
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.removeAllViews()
            webView.destroy()
        }
    }

    val canUseLink = currentUrl.let { url ->
        (url.startsWith("http://") || url.startsWith("https://")) &&
            !url.contains("accounts.google.com", ignoreCase = true) &&
            !url.contains("google.com/ServiceLogin", ignoreCase = true)
    }
    val onGoogleLogin = currentUrl.contains("accounts.google.com", ignoreCase = true)

    Column(modifier = Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 4.dp, end = 4.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(AppIcons.Close, contentDescription = "بستن مرورگر")
                }
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                AppIcons.Lock,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (address.isEmpty()) {
                                    Text(
                                        "جستجو یا نشانی وب",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                                BasicTextField(
                                    value = address,
                                    onValueChange = { address = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { editing = it.isFocused },
                                    singleLine = true,
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = MaterialTheme.colorScheme.onSurface,
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(onGo = { loadUrl(address) }),
                                )
                            }
                        }
                    }
                }
                IconButton(onClick = {
                    if (currentUrl == BrowserSupport.START_URL) loadStartPage() else webView.reload()
                }) {
                    Icon(AppIcons.Refresh, contentDescription = "بارگذاری دوباره")
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(topStart = 18.dp, topEnd = 8.dp, bottomEnd = 18.dp, bottomStart = 8.dp),
            color = if (loggedIn) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.secondaryContainer,
            contentColor = if (loggedIn) MaterialTheme.colorScheme.onPrimaryContainer
            else MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp)
                .padding(bottom = 6.dp),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (loggedIn) AppIcons.CheckCircle else AppIcons.Person,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    when {
                        loggedIn -> "نشست یوتیوب فعال است و به دانلودها داده می‌شود."
                        onGoogleLogin -> "اگر گوگل ورود را مسدود کرد، «راهنما» را بزن؛ راه جایگزین دارد."
                        else -> "برای دانلود محتوای خصوصی، در یوتیوب وارد شوید. ورود گوگل داخل WebView گاهی مسدود می‌شود."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                SnapTextButton(
                    text = "راهنما",
                    onClick = { showLoginHelp = true },
                    contentColor = if (loggedIn) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                )
                SnapTextButton(
                    text = if (loggedIn) "خروج" else "یوتیوب",
                    onClick = {
                        if (loggedIn) {
                            showLogoutDialog = true
                        } else {
                            loadUrl(BrowserSupport.YOUTUBE_URL)
                        }
                    },
                    contentColor = if (loggedIn) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        notice?.let { message ->
            Surface(
                shape = RoundedCornerShape(topStart = 16.dp, topEnd = 7.dp, bottomEnd = 16.dp, bottomStart = 7.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(bottom = 6.dp),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.weight(1f),
                    )
                    SnapTextButton(
                        text = "بستن",
                        onClick = { notice = null },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        if (loading) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AndroidView(
                factory = { webView },
                modifier = Modifier.fillMaxSize(),
            )
            errorMessage?.let { message ->
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                AppIcons.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(34.dp),
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = {
                                val target = currentUrl.takeIf { it.startsWith("http") } ?: address
                                loadUrl(target)
                            },
                            shape = RoundedCornerShape(50),
                        ) {
                            Text("تلاش دوباره")
                        }
                    }
                }
            }
        }

        Surface(color = MaterialTheme.colorScheme.surface) {
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BrowserNavButton(
                        icon = AppIcons.ArrowForward,
                        description = "بازگشت به صفحه قبل",
                        enabled = canGoBack,
                        onClick = { webView.goBack() },
                    )
                    BrowserNavButton(
                        icon = AppIcons.ArrowBack,
                        description = "صفحه بعد",
                        enabled = canGoForward,
                        onClick = { webView.goForward() },
                    )
                    BrowserNavButton(
                        icon = AppIcons.Home,
                        description = "صفحه شروع",
                        enabled = true,
                        onClick = { loadStartPage() },
                    )
                    BrowserNavButton(
                        icon = AppIcons.Monitor,
                        description = if (desktopMode) "حالت موبایل" else "حالت دسکتاپ",
                        enabled = true,
                        selected = desktopMode,
                        onClick = { setDesktopMode(!desktopMode) },
                    )
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = { onUseLink(currentUrl) },
                        enabled = canUseLink,
                        shape = RoundedCornerShape(50),
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier.height(40.dp),
                    ) {
                        Icon(
                            AppIcons.DownloadTray,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "استفاده برای دانلود",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    if (showLoginHelp) {
        AlertDialog(
            onDismissRequest = { showLoginHelp = false },
            title = { Text("ورود گوگل در مرورگر داخلی") },
            text = {
                Text(
                    "گوگل گاهی ورود داخل WebView را مسدود می‌کند («این مرورگر یا اپ ممکن است امن نباشد»). " +
                        "SnapForge نشانی مرورگر را شبیه کروم می‌کند، ولی تضمینی نیست.\n\n" +
                        "راه‌های جایگزین:\n" +
                        "۱) همین‌جا دوباره تلاش کن؛ گاهی جواب می‌دهد.\n" +
                        "۲) در مرورگر سیستم وارد شو — ولی کوکی آن به SnapForge منتقل نمی‌شود، " +
                        "پس برای دانلود خصوصی کافی نیست.\n" +
                        "۳) مطمئن‌ترین راه: در کامپیوتر وارد یوتیوب شو، با افزونه‌ی خروجی کوکی " +
                        "فایل cookies.txt (قالب Netscape) بگیر و اینجا واردش کن؛ نشست به دانلودها داده می‌شود.\n\n" +
                        "فایل کوکی مثل رمز عبور است؛ آن را با کسی به اشتراک نگذار."
                )
            },
            confirmButton = {
                SnapTextButton(
                    text = "وارد کردن cookies.txt",
                    onClick = { cookieImportLauncher.launch(arrayOf("*/*")) },
                )
            },
            dismissButton = {
                Row {
                    SnapTextButton(
                        text = "مرورگر سیستم",
                        onClick = {
                            showLoginHelp = false
                            openExternal(
                                currentUrl.takeIf { it.startsWith("http") }
                                    ?: BrowserSupport.YOUTUBE_URL,
                            )
                        },
                    )
                    SnapTextButton(text = "بستن", onClick = { showLoginHelp = false })
                }
            },
        )
    }

    pendingDownload?.let { download ->
        AlertDialog(
            onDismissRequest = { pendingDownload = null },
            title = { Text("دانلود شناسایی شد") },
            text = {
                Text(
                    (download.fileName?.let { "$it\n" } ?: "") +
                        "این لینک مستقیم فایل است. با SnapForge دانلودش کنم؟"
                )
            },
            confirmButton = {
                SnapTextButton(
                    text = "استفاده برای دانلود",
                    onClick = {
                        pendingDownload = null
                        onUseLink(download.url)
                    },
                )
            },
            dismissButton = {
                Row {
                    SnapTextButton(
                        text = "مرورگر سیستم",
                        onClick = {
                            pendingDownload = null
                            openExternal(download.url)
                        },
                    )
                    SnapTextButton(text = "انصراف", onClick = { pendingDownload = null })
                }
            },
        )
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("خروج از حساب‌ها") },
            text = {
                Text(
                    "همه کوکی‌های مرورگر داخلی پاک شود؟ برای دانلود محتوای خصوصی باید دوباره وارد شوی."
                )
            },
            confirmButton = {
                SnapTextButton(
                    text = "خروج",
                    onClick = {
                        showLogoutDialog = false
                        CookieStore.clear(context)
                        loggedIn = false
                        webView.clearCache(true)
                        webView.clearHistory()
                        loadStartPage()
                    },
                    contentColor = MaterialTheme.colorScheme.error,
                )
            },
            dismissButton = {
                SnapTextButton(text = "انصراف", onClick = { showLogoutDialog = false })
            },
        )
    }
}

@Composable
private fun BrowserNavButton(
    icon: ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
    selected: Boolean = false,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            icon,
            contentDescription = description,
            tint = when {
                selected -> MaterialTheme.colorScheme.secondary
                enabled -> MaterialTheme.colorScheme.onSurface
                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
            },
        )
    }
}
