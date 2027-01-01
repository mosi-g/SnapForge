package com.mosi.snapforge.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.net.http.SslError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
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

/**
 * Full-screen in-app browser. Its WebView cookie jar keeps site logins
 * across restarts; CookieStore converts those cookies into a private
 * Netscape file that yt-dlp uses for authenticated metadata/downloads.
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
    val startUrl = remember {
        initialUrl.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            ?: BrowserSupport.HOME_URL
    }
    var address by remember { mutableStateOf(startUrl) }
    var currentUrl by remember { mutableStateOf(startUrl) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableStateOf(5) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf(false) }
    var loggedIn by remember { mutableStateOf(CookieStore.hasYouTubeLogin(context)) }
    var showLogoutDialog by remember { mutableStateOf(false) }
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
            // Google blocks sign-in from WebView's default "; wv" UA. Strip
            // the WebView markers so the login page sees a regular Chrome
            // mobile browser, with a fixed fallback for unusual OEM builds.
            val defaultUa = settings.userAgentString.orEmpty()
            val cleanedUa = defaultUa.replace("; wv", "").replace(" Version/4.0", "")
            settings.userAgentString = if (cleanedUa.contains("Chrome/")) {
                cleanedUa
            } else {
                CHROME_MOBILE_UA
            }
            setBackgroundColor(android.graphics.Color.WHITE)
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        }
    }

    fun loadUrl(raw: String) {
        val target = BrowserSupport.normalizeBrowserInput(raw)
        address = target
        editing = false
        errorMessage = null
        focusManager.clearFocus()
        webView.loadUrl(target)
    }

    BackHandler {
        if (webView.canGoBack()) webView.goBack() else onClose()
    }

    DisposableEffect(webView) {
        val client = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val scheme = request?.url?.scheme?.lowercase()
                return scheme != "http" && scheme != "https"
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (!url.isNullOrBlank()) {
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
                if (!url.isNullOrBlank() && url != "about:blank") {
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
            webView.loadUrl(startUrl)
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
                IconButton(onClick = { webView.reload() }) {
                    Icon(AppIcons.Refresh, contentDescription = "بارگذاری دوباره")
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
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
                    if (loggedIn) "نشست یوتیوب فعال است و به دانلودها داده می‌شود."
                    else "برای دانلود محتوای خصوصی، در یوتیوب وارد شوید.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                SnapTextButton(
                    text = if (loggedIn) "خروج" else "یوتیوب",
                    onClick = {
                        if (loggedIn) {
                            showLogoutDialog = true
                        } else {
                            loadUrl(BrowserSupport.HOME_URL)
                        }
                    },
                    contentColor = if (loggedIn) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                )
            }
        }

        if (loading) {
            LinearProgressIndicator(
                progress = { progress.coerceIn(0, 100) / 100f },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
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
                        description = "یوتیوب",
                        enabled = true,
                        onClick = { loadUrl(BrowserSupport.HOME_URL) },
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
                        latestOnUrlChanged.value(BrowserSupport.HOME_URL)
                        loadUrl(BrowserSupport.HOME_URL)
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
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(
            icon,
            contentDescription = description,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
        )
    }
}
