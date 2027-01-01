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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp),
    ) {
        Text(
            "تنظیمات",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 14.dp, bottom = 2.dp),
        )

        SettingsSectionLabel("عمومی")
        SettingsCard {
            SettingsRow(
                icon = AppIcons.Moon,
                label = "پوسته",
                value = themeLabel(state.themeMode),
                onClick = { dialog = SettingsDialog.THEME },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.CheckCircle,
                label = "به خاطر بسپار انتخاب را",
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
                label = "مرورگر داخلی",
                value = if (browserLoggedIn) "یوتیوب: وارد شده" else "ورود به یوتیوب",
                onClick = onOpenBrowser,
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Folder,
                label = "پوشه دانلود",
                value = "Downloads/SnapForge",
                onClick = { dialog = SettingsDialog.FOLDER },
            )
        }

        SettingsSectionLabel("دانلود")
        SettingsCard {
            SettingsRow(
                icon = AppIcons.Refresh,
                label = "موتور دانلود (yt-dlp)",
                value = engineSummary(state),
                loading = state.engineUpdating,
                onClick = { dialog = SettingsDialog.ENGINE },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Delete,
                label = "تاریخچه دانلود",
                value = if (state.history.isEmpty()) "خالی" else "${faNum(state.history.size)} مورد",
                onClick = { dialog = SettingsDialog.HISTORY },
            )
        }

        SettingsSectionLabel("اطلاعات")
        SettingsCard {
            SettingsRow(
                icon = AppIcons.Share,
                label = "اشتراک‌گذاری SnapForge",
                onClick = {
                    shareText(
                        context,
                        "SnapForge — دانلودر متن‌باز و تمیز برای اندروید:\n$REPO_URL",
                    )
                },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Chat,
                label = "گزارش مشکل",
                onClick = { openUrl(context, ISSUES_URL) },
            )
            SettingsDivider()
            SettingsRow(
                icon = AppIcons.Info,
                label = "درباره SnapForge",
                value = "نسخه ${faDigits(version)}",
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

private fun engineSummary(state: DownloadUiState): String = when {
    state.enginePreparing -> "در حال آماده‌سازی…"
    state.engineUpdating -> "در حال به‌روزرسانی…"
    state.engineVersion.isNotBlank() -> faDigits(state.engineVersion)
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پوسته") },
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
                        Text(themeLabel(mode), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            SnapTextButton(text = "بستن", onClick = onDismiss)
        },
    )
}

@Composable
private fun FolderDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val path = remember { DownloadEngine.downloadDir().absolutePath }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("پوشه دانلود") },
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
                    "فایل‌ها در Downloads/SnapForge ذخیره می‌شوند. صف دانلود به‌صورت متوالی پردازش می‌شود " +
                        "و موارد باقی‌مانده پس از بستن و باز کردن دوباره برنامه ادامه پیدا می‌کنند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            SnapTextButton(text = "بستن", onClick = onDismiss)
        },
        dismissButton = {
            SnapTextButton(
                text = "کپی مسیر",
                onClick = { copyText(context, path, toast = "مسیر پوشه کپی شد.") },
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("موتور دانلود (yt-dlp)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "نسخه: " + when {
                        state.engineVersion.isNotBlank() -> faDigits(state.engineVersion)
                        state.enginePreparing -> "در حال آماده‌سازی…"
                        else -> "—"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "جستجو، بررسی لینک و دانلود با yt-dlp و FFmpeg از طریق کتابخانه youtubedl-android " +
                        "انجام می‌شود. به‌روزرسانی، نسخه پایدار yt-dlp را دریافت می‌کند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                state.engineMessage?.let { message ->
                    val isError = message.startsWith("به‌روزرسانی موتور ناموفق")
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
                    Text("در حال به‌روزرسانی…")
                } else {
                    Text("به‌روزرسانی موتور")
                }
            }
        },
        dismissButton = {
            SnapTextButton(text = "بستن", onClick = onDismiss)
        },
    )
}

@Composable
private fun HistoryDialog(
    count: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("تاریخچه دانلود") },
        text = {
            Text(
                if (count > 0) {
                    "همه ${faNum(count)} مورد از تاریخچه دانلود پاک شود؟ " +
                        "فایل‌های ذخیره‌شده روی حافظه حذف نمی‌شوند."
                } else {
                    "هنوز موردی در تاریخچه دانلود نیست."
                }
            )
        },
        confirmButton = {
            if (count > 0) {
                SnapTextButton(
                    text = "پاک کردن",
                    onClick = onConfirm,
                    contentColor = MaterialTheme.colorScheme.error,
                )
            } else {
                SnapTextButton(text = "بستن", onClick = onDismiss)
            }
        },
        dismissButton = {
            if (count > 0) {
                SnapTextButton(text = "انصراف", onClick = onDismiss)
            }
        },
    )
}

@Composable
private fun AboutDialog(version: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("درباره SnapForge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "نسخه ${faDigits(version)} — دانلودر متن‌باز با Kotlin و Jetpack Compose.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "جستجو در یوتیوب، یوتیوب موزیک، ساندکلاد و دیلی‌موشن، مرورگر داخلی برای " +
                        "ورود به حساب و دانلود محتوای خصوصی، انتخاب فرمت دقیق و صف دانلود متوالی.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "نشست مرورگر فقط روی همین دستگاه نگه داشته می‌شود و کوکی‌ها تنها برای yt-dlp استفاده می‌شوند.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "موتور دانلود: yt-dlp و FFmpeg از طریق کتابخانه youtubedl-android (مجوز GPL-3.0).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "این برنامه بازنویسی تمیز و مستقل است؛ هیچ کد یا منبعی از اپلیکیشن SnapTube در آن استفاده نشده است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "مجوز: GPL-3.0",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            SnapTextButton(text = "بستن", onClick = onDismiss)
        },
        dismissButton = {
            SnapTextButton(text = "GitHub", onClick = { openUrl(context, REPO_URL) })
        },
    )
}

private const val REPO_URL = "https://github.com/mosi-g/SnapForge"
private const val ISSUES_URL = "$REPO_URL/issues"
