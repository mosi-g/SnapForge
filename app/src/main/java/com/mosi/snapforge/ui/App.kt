package com.mosi.snapforge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mosi.snapforge.engine.BrowserSupport
import com.mosi.snapforge.engine.LinkGuard

@Composable
fun SnapForgeApp(vm: MainViewModel) {
    val state by vm.uiState.collectAsState()
    // v5: the app always opens on the home/search tab (tab 0), never on
    // the browser/YouTube — so this is plain remember, not saveable.
    var tab by remember { mutableIntStateOf(0) }
    var browserReturnTab by remember { mutableIntStateOf(0) }

    val openBrowser: () -> Unit = {
        if (tab != 1) browserReturnTab = tab
        tab = 1
    }
    val closeBrowser: () -> Unit = {
        tab = browserReturnTab.takeIf { it != 1 } ?: 0
    }

    // v7: FA = RTL, EN = LTR, switched live from Settings/Home toggle.
    val strings = stringsFor(state.language)
    CompositionLocalProvider(
        LocalLayoutDirection provides
            if (state.language == com.mosi.snapforge.data.AppLanguage.EN) LayoutDirection.Ltr
            else LayoutDirection.Rtl,
        LocalStrings provides strings,
        LocalAppLanguage provides state.language,
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                bottomBar = {
                    if (tab != 1) {
                        SnapBottomBar(
                            selectedTab = tab,
                            activeCount = state.activeDownloads.size,
                            onSelect = { index ->
                                if (index == 1) openBrowser() else tab = index
                            },
                        )
                    }
                },
            ) { padding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(padding),
                ) {
                    when (tab) {
                        0 -> HomeScreen(
                            state = state,
                            vm = vm,
                            onOpenDownloads = { tab = 2 },
                            onOpenBrowser = openBrowser,
                        )
                        1 -> BrowserScreen(
                            initialUrl = vm.lastBrowserUrl ?: BrowserSupport.START_URL,
                            onClose = closeBrowser,
                            onUseLink = { url ->
                                tab = 0
                                vm.onBrowserUrl(url)
                            },
                            onUrlChanged = vm::rememberBrowserUrl,
                        )
                        2 -> DownloadsScreen(state, vm)
                        else -> SettingsScreen(
                            state = state,
                            vm = vm,
                            onOpenBrowser = openBrowser,
                        )
                    }
                }
            }

            state.info?.let { info ->
                FormatSheet(info = info, state = state, vm = vm)
            }

            // A link shared/viewed from another app is only processed
            // after this explicit confirmation (see MainViewModel).
            state.pendingSharedLink?.let { sharedUrl ->
                AlertDialog(
                    onDismissRequest = vm::dismissSharedLink,
                    title = { Text(strings.sharedLinkTitle) },
                    text = {
                        Column {
                            Text(
                                strings.sharedLinkBody,
                                style = MaterialTheme.typography.bodyMedium,
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                LinkGuard.hostOf(sharedUrl) ?: sharedUrl,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                sharedUrl,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 4,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    confirmButton = {
                        SnapTextButton(
                            text = strings.checkIt,
                            onClick = {
                                tab = 0
                                vm.confirmSharedLink()
                            },
                        )
                    },
                    dismissButton = {
                        SnapTextButton(text = strings.cancel, onClick = vm::dismissSharedLink)
                    },
                )
            }
        }
    }
}

@Composable
private fun SnapBottomBar(
    selectedTab: Int,
    activeCount: Int,
    onSelect: (Int) -> Unit,
) {
    val strings = LocalStrings.current
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 0.dp) {
        Column {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BottomTab(
                    label = strings.tabDownload,
                    icon = AppIcons.Search,
                    selected = selectedTab == 0,
                    onClick = { onSelect(0) },
                    modifier = Modifier.weight(1f),
                )
                BottomTab(
                    label = strings.tabBrowser,
                    icon = AppIcons.Globe,
                    selected = selectedTab == 1,
                    onClick = { onSelect(1) },
                    modifier = Modifier.weight(1f),
                )
                BottomTab(
                    label = strings.tabLibrary,
                    icon = AppIcons.VideoLibrary,
                    selected = selectedTab == 2,
                    onClick = { onSelect(2) },
                    badgeCount = activeCount,
                    modifier = Modifier.weight(1f),
                )
                BottomTab(
                    label = strings.tabSettings,
                    icon = AppIcons.Settings,
                    selected = selectedTab == 3,
                    onClick = { onSelect(3) },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun BottomTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    badgeCount: Int = 0,
) {
    val tint = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurfaceVariant
    Column(
        modifier = modifier
            .fillMaxHeight()
            .clickable(role = Role.Tab, onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(
                        if (selected) MaterialTheme.colorScheme.primaryContainer
                        else Color.Transparent
                    )
                    .padding(horizontal = 15.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )
            }
            if (badgeCount > 0) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 8.dp, y = (-6).dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.error)
                        .padding(horizontal = 4.dp, vertical = 1.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        LocalStrings.current.num(badgeCount),
                        color = MaterialTheme.colorScheme.onError,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            }
        }
        Spacer(Modifier.height(3.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}
