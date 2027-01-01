package com.mosi.snapforge.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.CookieStore
import com.mosi.snapforge.engine.DownloadEngine

private enum class SettingsDialog { THEME, FOLDER, ENGINE, HISTORY, ABOUT }

@Composable
fun SettingsScreen(
    state: DownloadUiState,
    vm: MainViewModel,
    onOpenBrowser: () -> Unit,
) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    val browserLoggedIn = remember { CookieStore.hasYouTubeLogin(context) }
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    val strings = LocalStrings.current

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        Text(
            strings.settings,
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 2.dp),
        )

        SettingsSectionLabel(strings.general)
        SettingsCard {
            SettingsRow(
                icon = AppIcons.Moon,
                label = strings.theme,
                value = themeLabel(strings, state.themeMode),
                onClick = { dialog = SettingsDialog.THEME },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Globe,
                label = strings.languageLabel,
                value = strings.languageName,
                onClick = {
                    vm.selectLanguage(
                        if (state.language == com.mosi.snapforge.data.AppLanguage.FA)
                            com.mosi.snapforge.data.AppLanguage.EN
                        else com.mosi.snapforge.data.AppLanguage.FA
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.CheckCircle,
                label = strings.rememberChoiceLabel,
                trailing = {
                    Switch(
                        checked = state.rememberChoice,
                        onCheckedChange = null,
                    )
                },
                onClick = { vm.setRememberChoice(!state.rememberChoice) },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Globe,
                label = strings.internalBrowser,
                value = if (browserLoggedIn) strings.youtubeSignedIn else strings.signInYoutube,
                onClick = onOpenBrowser,
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Folder,
                label = strings.downloadFolder,
                value = "Downloads/SnapForge",
                onClick = { dialog = SettingsDialog.FOLDER },
            )
        }

        SettingsSectionLabel(strings.tabDownload)
        SettingsCard {
            SettingsRow(
                icon = AppIcons.Refresh,
                label = strings.engineLabel,
                value = engineSummary(strings, state),
                loading = state.engineUpdating,
                onClick = { dialog = SettingsDialog.ENGINE },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Delete,
                label = strings.downloadHistory,
                value = if (state.history.isEmpty()) strings.empty else strings.itemsCount(state.history.size),
                onClick = { dialog = SettingsDialog.HISTORY },
            )
        }

        SettingsSectionLabel(strings.infoSection)
        SettingsCard {
            SettingsRow(
                icon = AppIcons.Share,
                label = strings.shareSnapForge,
                onClick = {
                    shareText(context, strings, strings.shareSnapForgeText(REPO_URL))
                },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Chat,
                label = strings.reportIssue,
                onClick = { openUrl(context, strings, ISSUES_URL) },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Info,
                label = strings.aboutSnapForge,
                value = strings.versionLabel(version),
                onClick = { dialog = SettingsDialog.ABOUT },
            )
        }
    }

    when (dialog) {
        SettingsDialog.THEME -> ThemeDialog(
            current = state.themeMode,
            onSelect = {
                vm.selectTheme(it)
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        SettingsDialog.FOLDER -> FolderDialog(onDismiss = { dialog = null })
        SettingsDialog.ENGINE -> EngineDialog(
            state = state,
            onUpdate = vm::updateEngine,
            onDismiss = { dialog = null },
        )
        SettingsDialog.HISTORY -> HistoryDialog(
            count = state.history.size,
            onConfirm = {
                vm.clearHistory()
                dialog = null
            },
            onDismiss = { dialog = null },
        )
        SettingsDialog.ABOUT -> AboutDialog(
            version = version,
            onDismiss = { dialog = null },
        )
        null -> Unit
    }
}

private fun engineSummary(strings: SnapStrings, state: DownloadUiState): String = when {
    state.enginePreparing -> strings.preparingEllipsis
    state.engineUpdating -> strings.updatingEllipsis
    state.engineVersion.isNotBlank() -> strings.digits(state.engineVersion)
    else -> "—"
}

@Composable
private fun SettingsSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
    ) {
        Column(content = { content() })
    }
}

@Composable
private fun SettingsDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 56.dp, end = 16.dp),
        color = MaterialTheme.colorScheme.outlineVariant,
    )
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    label: String,
    value: String? = null,
    loading: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(18.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (loading) {
            CircularProgressIndicator(
                modifier = Modifier.size(18.dp),
                strokeWidth = 2.dp,
            )
            Spacer(Modifier.width(6.dp))
        } else if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 170.dp),
            )
            Spacer(Modifier.width(6.dp))
        }
        if (trailing != null) {
            trailing()
        } else {
            Icon(
                AppIcons.ChevronForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier
                    .size(20.dp)
                    .graphicsLayer(scaleX = -1f),
            )
        }
    }
}

@Composable
private fun ThemeDialog(
    current: ThemeMode,
    onSelect: (ThemeMode) -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.theme) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                ThemeMode.entries.forEach { mode ->
                    val selected = current == mode
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelect(mode) }
                            .padding(horizontal = 6.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            if (selected) AppIcons.CheckCircle else AppIcons.RadioUnchecked,
                            contentDescription = null,
                            tint = if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(themeLabel(strings, mode), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            SnapTextButton(text = strings.closePlain, onClick = onDismiss)
        },
    )
}

@Composable
private fun FolderDialog(onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    val path = remember { DownloadEngine.downloadDir().absolutePath }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.downloadFolder) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        path,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(12.dp),
                    )
                }
                Text(
strings.folderDialogBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            SnapTextButton(text = strings.closePlain, onClick = onDismiss)
        },
        dismissButton = {
            SnapTextButton(
                text = strings.copyPath,
                onClick = { copyText(context, strings, path, toast = strings.folderPathCopied) },
            )
        },
    )
}

@Composable
private fun EngineDialog(
    state: DownloadUiState,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.engineLabel) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    strings.engineVersionLabel(
                        when {
                            state.engineVersion.isNotBlank() -> strings.digits(state.engineVersion)
                            state.enginePreparing -> strings.preparingEllipsis
                            else -> "—"
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
strings.engineDialogBody,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.engineMessage?.let { message ->
                    val isError = message.startsWith(strings.engineUpdateFailed("").trimEnd(':', ' '))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isError) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onUpdate,
                enabled = !state.engineUpdating && !state.enginePreparing,
                shape = RoundedCornerShape(50),
            ) {
                if (state.engineUpdating) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(strings.updatingEllipsis)
                } else {
                    Text(strings.updateEngine)
                }
            }
        },
        dismissButton = {
            SnapTextButton(text = strings.closePlain, onClick = onDismiss)
        },
    )
}

@Composable
private fun HistoryDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val strings = LocalStrings.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.downloadHistory) },
        text = {
            Text(
                if (count > 0) strings.clearHistoryBody(count) else strings.historyEmpty
            )
        },
        confirmButton = {
            if (count > 0) {
                SnapTextButton(
                    text = strings.clear,
                    onClick = onConfirm,
                    contentColor = MaterialTheme.colorScheme.error,
                )
            } else {
                SnapTextButton(text = strings.closePlain, onClick = onDismiss)
            }
        },
        dismissButton = {
            if (count > 0) {
                SnapTextButton(text = strings.cancel, onClick = onDismiss)
            }
        },
    )
}

@Composable
private fun AboutDialog(version: String, onDismiss: () -> Unit) {
    val strings = LocalStrings.current
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(strings.aboutSnapForge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    strings.aboutVersion(version),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
strings.aboutBody2,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    strings.aboutBody3,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    strings.aboutBody4,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    strings.aboutBody5,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    strings.licenseLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            SnapTextButton(text = strings.closePlain, onClick = onDismiss)
        },
        dismissButton = {
            SnapTextButton(text = "GitHub", onClick = { openUrl(context, strings, REPO_URL) })
        },
    )
}

private const val REPO_URL = "https://github.com/mosi-g/SnapForge"
private const val ISSUES_URL = "$REPO_URL/issues"
