package com.mosi.snapforge.ui

import android.content.Intent
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import com.mosi.snapforge.engine.LinkGuard

/**
 * Full-screen in-app browser (WebView; see REVIEW-SnapForge-v5.md for why
 * GeckoView was not adopted). Its cookie jar keeps site logins across
 * restarts; CookieStore converts those cookies into a private Netscape
 * file that yt-dlp uses for authenticated metadata/downloads.
 */
@Composable
fun BrowserScreen(
    initialUrl: String,
    onClose: () -> Unit,
    onUseLink: (String) -> Unit,
    onUrlChanged: (String) -> Unit,
) {
    val context = LocalContext.current
    val strings = LocalStrings.current
    val pageBackground = MaterialTheme.colorScheme.background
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
    var pendingExternal by remember { mutableStateOf<PendingExternal?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var desktopMode by rememberSaveable { mutableStateOf(false) }
    val latestOnUrlChanged = rememberUpdatedState(onUrlChanged)

    val webView = remember(context) { createBrowserWebView(context, pageBackground) }
    val mobileUa = remember(webView) { webView.settings.userAgentString }

    val linkGate = BrowserLinkGate(
        context = context,
        strings = strings,
        onNotice = { notice = it },
        onPendingDownload = { pendingDownload = it },
        onPendingExternal = { pendingExternal = it },
    )
    fun openExternal(url: String) = linkGate.openExternal(url)
    fun handleNavigation(url: String?): Boolean = linkGate.handleNavigation(url)

    fun loadStartPage() {
        currentUrl = BrowserSupport.START_URL
        address = ""
        editing = false
        errorMessage = null
        loading = false
        latestOnUrlChanged.value(BrowserSupport.START_URL)
        focusManager.clearFocus()
        // Native start page is drawn over the WebView; keep it blank.
        webView.loadUrl("about:blank")
    }

    fun loadUrl(raw: String) {
        val typedScheme = LinkGuard.schemeOf(raw.trim())
        // "localhost:8080" is host:port, not a scheme; only route typed
        // input through the gate for real schemes (intent://, tel:, file:).
        if (typedScheme != null && typedScheme != "http" && typedScheme != "https" &&
            raw.trim() != BrowserSupport.START_URL &&
            (raw.contains("://") || LinkGuard.isDangerousScheme(typedScheme) ||
                typedScheme in setOf("intent", "tel", "mailto", "sms", "smsto", "geo", "market"))
        ) {
            handleNavigation(raw.trim())
            return
        }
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
            strings.cookiesImported(count)
        } else {
            strings.noUsableCookies
        }
        loggedIn = CookieStore.hasYouTubeLogin(context)
        showLoginHelp = false
    }

    BackHandler {
        if (webView.canGoBack()) webView.goBack() else onClose()
    }

    DisposableEffect(webView) {
        installBrowserClients(
            webView = webView,
            context = context,
            strings = strings,
            callbacks = BrowserClientCallbacks(
                onPendingDownload = { pendingDownload = it },
                onNotice = { notice = it },
                onNavigate = { url -> handleNavigation(url) },
                onPageStarted = { url ->
                    if (url != null) {
                        currentUrl = url
                        if (!editing) address = url
                        latestOnUrlChanged.value(url)
                    }
                    loading = true
                    progress = 5
                    errorMessage = null
                },
                onPageFinished = { url, back, forward ->
                    loading = false
                    progress = 100
                    if (url != null) {
                        currentUrl = url
                        if (!editing) address = url
                        latestOnUrlChanged.value(url)
                    }
                    canGoBack = back
                    canGoForward = forward
                    loggedIn = CookieStore.hasYouTubeLogin(context)
                },
                onProgress = { newProgress ->
                    progress = newProgress
                    if (newProgress >= 100) loading = false
                },
                onLoadError = { message ->
                    loading = false
                    errorMessage = message
                },
            ),
        )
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
                    Icon(AppIcons.Close, contentDescription = strings.close)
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
                                        strings.addressHint,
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
                    Icon(AppIcons.Refresh, contentDescription = strings.reload)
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
                        loggedIn -> strings.sessionActive
                        onGoogleLogin -> strings.googleBlockedHint
                        else -> strings.signInPrompt
                    },
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                SnapTextButton(
                    text = strings.help,
                    onClick = { showLoginHelp = true },
                    contentColor = if (loggedIn) MaterialTheme.colorScheme.onPrimaryContainer
                    else MaterialTheme.colorScheme.onSecondaryContainer,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                )
                SnapTextButton(
                    text = if (loggedIn) strings.logout else strings.youtube,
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
                        text = strings.closePlain,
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
            if (currentUrl == BrowserSupport.START_URL && errorMessage == null) {
                BrowserStartPage(onOpen = { loadUrl(it) })
            }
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
                            Text(strings.retry)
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
                        description = strings.back,
                        enabled = canGoBack,
                        onClick = { webView.goBack() },
                    )
                    BrowserNavButton(
                        icon = AppIcons.ArrowBack,
                        description = strings.forward,
                        enabled = canGoForward,
                        onClick = { webView.goForward() },
                    )
                    BrowserNavButton(
                        icon = AppIcons.Home,
                        description = strings.home,
                        enabled = true,
                        onClick = { loadStartPage() },
                    )
                    BrowserNavButton(
                        icon = AppIcons.Monitor,
                        description = if (desktopMode) strings.mobileMode else strings.desktopMode,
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
                            strings.useForDownload,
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
        LoginHelpDialog(
            onImportCookies = { cookieImportLauncher.launch(arrayOf("*/*")) },
            onSystemBrowser = {
                showLoginHelp = false
                openExternal(
                    currentUrl.takeIf { it.startsWith("http") }
                        ?: BrowserSupport.YOUTUBE_URL,
                )
            },
            onDismiss = { showLoginHelp = false },
        )
    }

    pendingDownload?.let { download ->
        PendingDownloadDialog(
            download = download,
            onUseLink = {
                pendingDownload = null
                onUseLink(download.url)
            },
            onSystemBrowser = {
                pendingDownload = null
                openExternal(download.url)
            },
            onDismiss = { pendingDownload = null },
        )
    }

    pendingExternal?.let { external ->
        PendingExternalDialog(
            external = external,
            onOpen = {
                pendingExternal = null
                runCatching { context.startActivity(external.intent) }
                    .onFailure {
                        val fallback = external.fallbackUrl
                        if (fallback != null) {
                            loadUrl(fallback)
                        } else {
                            notice = strings.linkNotOpenedOtherApp
                        }
                    }
            },
            onDismiss = { pendingExternal = null },
        )
    }

    if (showLogoutDialog) {
        LogoutDialog(
            onConfirm = {
                showLogoutDialog = false
                CookieStore.clear(context)
                loggedIn = false
                webView.clearCache(true)
                webView.clearHistory()
                loadStartPage()
            },
            onDismiss = { showLogoutDialog = false },
        )
    }
}
