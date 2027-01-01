package com.mosi.snapforge

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mosi.snapforge.data.ThemeMode
import com.mosi.snapforge.ui.MainViewModel
import com.mosi.snapforge.ui.SnapForgeApp
import com.mosi.snapforge.ui.SnapForgeTheme
import com.mosi.snapforge.ui.extractUrl

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    // v8: download progress lives in a foreground-service notification.
    // Denial is fine — downloads still run, only the notification hides.
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        // Only on a fresh start: on recreation the ViewModel already
        // holds (or the user already dismissed) the pending link.
        if (savedInstanceState == null) handleShare(intent)
        setContent {
            val state by viewModel.uiState.collectAsState()
            val dark = when (state.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            SnapForgeTheme(darkTheme = dark) {
                SnapForgeApp(viewModel)
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
        val granted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.POST_NOTIFICATIONS,
        ) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
    }

    /**
     * ACTION_SEND (share sheet) and ACTION_VIEW (link opened with
     * SnapForge) both land here. Nothing is processed yet:
     * [MainViewModel.onSharedLink] only stages the link for the
     * confirmation dialog and rejects local/private addresses.
     */
    private fun handleShare(intent: Intent?) {
        val text = when (intent?.action) {
            Intent.ACTION_SEND -> intent.getStringExtra(Intent.EXTRA_TEXT)
            Intent.ACTION_VIEW -> intent.dataString
            else -> null
        } ?: return
        val url = extractUrl(text) ?: return
        viewModel.onSharedLink(url)
    }
}
