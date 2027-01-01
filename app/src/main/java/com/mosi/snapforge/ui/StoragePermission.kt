package com.mosi.snapforge.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.core.content.ContextCompat

/**
 * Android 8/9 (API 26-28) only: writing into the public Downloads folder
 * needs WRITE_EXTERNAL_STORAGE at runtime. The manifest declares it with
 * maxSdkVersion=28, so on Android 10+ this is always a no-op and the
 * permission is never requested.
 */
fun legacyStoragePermissionNeeded(context: Context): Boolean =
    Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
        ) != PackageManager.PERMISSION_GRANTED

/**
 * Returns a gate: pass the action that needs storage (enqueue a download,
 * retry a failed one). On Android 8/9 without the permission it asks first
 * and runs the action only when granted; [onDenied] runs otherwise so the
 * caller can say why nothing happened. Everywhere else the action runs
 * immediately.
 *
 * Limit: the pending action is held in composition state, so if the
 * activity is recreated while the system permission dialog is up, granting
 * runs nothing and the user taps download/retry once more (now granted).
 */
@Composable
fun rememberLegacyStorageGate(onDenied: () -> Unit): (action: () -> Unit) -> Unit {
    val context = androidx.compose.ui.platform.LocalContext.current
    val pending = remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        val action = pending.value
        pending.value = null
        if (granted) action?.invoke() else onDenied()
    }
    return remember(context, launcher) {
        { action: () -> Unit ->
            if (legacyStoragePermissionNeeded(context)) {
                pending.value = action
                launcher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            } else {
                action()
            }
        }
    }
}
