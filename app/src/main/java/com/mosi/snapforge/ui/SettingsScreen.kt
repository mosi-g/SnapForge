package com.mosi.snapforge.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.engine.DownloadEngine

@Composable
fun SettingsScreen(state: DownloadUiState, vm: MainViewModel) {
    val context = LocalContext.current
    val version = remember(context) {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty()
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("تنظیمات", style = MaterialTheme.typography.headlineMedium)

        Text("پوسته", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ThemeMode.entries.forEach { mode ->
                FilterChip(
                    selected = state.themeMode == mode,
                    onClick = { vm.selectTheme(mode) },
                    label = { Text(themeLabel(mode)) },
                )
            }
        }

        SettingsCard {
            Text("موتور دانلود (yt-dlp)", style = MaterialTheme.typography.titleMedium)
            Text(
                "نسخه: " + state.engineVersion.ifBlank {
                    if (state.enginePreparing) "در حال آماده‌سازی…" else "—"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = vm::updateEngine,
                enabled = !state.engineUpdating,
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
            state.engineMessage?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        SettingsCard {
            Text("پوشه دانلود", style = MaterialTheme.typography.titleMedium)
            Text(
                DownloadEngine.downloadDir().absolutePath,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "فایل‌ها در Downloads/SnapForge ذخیره می‌شوند. صف دانلود به‌صورت متوالی پردازش می‌شود و پس از بستن برنامه، موارد باقی‌مانده در اجرای بعدی ادامه پیدا می‌کنند.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        SettingsCard {
            Text("درباره SnapForge", style = MaterialTheme.typography.titleMedium)
            Text(
                "نسخه ${faDigits(version)} — بازنویسی تمیز و متن‌باز با Kotlin و Jetpack Compose. " +
                    "جستجو در یوتیوب، یوتیوب موزیک، ساندکلاد و دیلی‌موشن، انتخاب فرمت دقیق " +
                    "و صف دانلود متوالی. موتور دانلود yt-dlp از طریق کتابخانه youtubedl-android " +
                    "(مجوز GPL-3.0) و FFmpeg.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "هیچ کد یا منبعی از اپلیکیشن SnapTube در این برنامه استفاده نشده است.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                "مجوز: GPL-3.0",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            content()
        }
    }
}
